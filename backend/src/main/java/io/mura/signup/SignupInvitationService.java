package io.mura.signup;

import io.mura.admin.AccountService;
import io.mura.admin.FirstAdministrator;
import io.mura.common.exception.ApiException;
import io.mura.common.i18n.Texts;
import io.mura.mail.MailService;
import io.mura.member.User;
import io.mura.member.UserRepository;
import io.mura.signup.dto.CreateSignupInvitationRequest;
import io.mura.signup.dto.InvitationPreview;
import io.mura.signup.dto.RegistrationInfo;
import io.mura.signup.dto.SignupInvitationResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

/**
 * Who may create an account. With {@code MURA_REGISTRATION=invitation}, an
 * account can only be created from a link an administrator mailed to that
 * very address, or with the address in {@code MURA_ADMIN_EMAIL}, so a new
 * instance can still get its first administrator. Invitations can be sent
 * whatever the mode; with registration open they are simply a friendlier
 * way in.
 */
@Service
public class SignupInvitationService {

    private static final Logger log = LoggerFactory.getLogger(SignupInvitationService.class);

    private final SignupInvitationRepository invitationRepository;
    private final UserRepository userRepository;
    private final AccountService accountService;
    private final FirstAdministrator firstAdministrator;
    private final MailService mailService;
    private final PasswordEncoder encoder;
    private final String setting;
    private final RegistrationMode mode;
    private final Duration lifetime;
    private final SecureRandom random = new SecureRandom();

    /**
     * Builds the service.
     *
     * @param invitationRepository the invitations
     * @param userRepository the accounts
     * @param accountService for the one definition of an administrator
     * @param firstAdministrator knows the address in {@code MURA_ADMIN_EMAIL}
     * @param mailService the mail sender
     * @param encoder hashes the links' secrets
     * @param setting {@code mura.registration.mode}: {@code open} (the
     *        default) or {@code invitation}
     * @param lifetimeDays how many days a link works, from
     *        {@code mura.invitations.lifetime-days}
     */
    public SignupInvitationService(
            SignupInvitationRepository invitationRepository,
            UserRepository userRepository,
            AccountService accountService,
            FirstAdministrator firstAdministrator,
            MailService mailService,
            PasswordEncoder encoder,
            @Value("${mura.registration.mode:open}") String setting,
            @Value("${mura.invitations.lifetime-days:14}") long lifetimeDays
    ) {
        this.invitationRepository = invitationRepository;
        this.userRepository = userRepository;
        this.accountService = accountService;
        this.firstAdministrator = firstAdministrator;
        this.mailService = mailService;
        this.encoder = encoder;
        this.setting = setting;
        this.mode = RegistrationMode.parse(setting);
        this.lifetime = Duration.ofDays(lifetimeDays);
    }

    /** Once the backend has started, says how registration is set. */
    @EventListener(ApplicationReadyEvent.class)
    public void onReady() {
        if (!RegistrationMode.isKnown(setting)) {
            log.warn("MURA_REGISTRATION is \"{}\", which is neither \"open\" nor \"invitation\": "
                    + "registration stays open to anyone.", setting);
        }
        log.info(mode == RegistrationMode.INVITATION
                ? "Registration is by invitation only (MURA_REGISTRATION=invitation)."
                : "Registration is open to anyone. Set MURA_REGISTRATION=invitation to restrict it.");
    }

    /**
     * How registration is set.
     *
     * @return the mode
     */
    public RegistrationMode mode() {
        return mode;
    }

    /**
     * What the sign-up page needs to know.
     *
     * @return the mode
     */
    public RegistrationInfo info() {
        return new RegistrationInfo(mode);
    }

    /**
     * Decides whether an address may create an account, before anything is
     * written. With registration open, anyone may; an invitation given
     * along is used if it is valid and for this address, and ignored
     * otherwise. By invitation, the address in {@code MURA_ADMIN_EMAIL}
     * needs none; anybody else needs a valid one for their own address.
     *
     * @param email the address, normalised
     * @param token the invitation link's value, or null
     * @return the invitation to mark as used once the account exists, if
     *         one applies
     * @throws ApiException 403 by invitation, with no invitation, or one
     *         for another address; 410 for a link that is unknown, expired,
     *         used or cancelled
     */
    @Transactional(readOnly = true)
    public Optional<SignupInvitation> admit(String email, String token) {
        boolean hasToken = token != null && !token.isBlank();

        if (mode == RegistrationMode.OPEN) {
            return hasToken
                    ? findLive(token).filter(i -> i.getEmail().equalsIgnoreCase(email))
                    : Optional.empty();
        }

        if (!hasToken) {
            if (firstAdministrator.isDesignated(email)) {
                return Optional.empty();
            }
            throw new ApiException(HttpStatus.FORBIDDEN, "error.signup.invitationRequired");
        }

        SignupInvitation invitation = findLive(token).orElseThrow(this::invalidLink);
        if (!invitation.getEmail().equalsIgnoreCase(email)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "error.signup.otherAddress", "email");
        }
        return Optional.of(invitation);
    }

    /**
     * Marks the invitation as used by the account just created.
     *
     * @param invitation what {@link #admit} returned
     * @param user the new account
     */
    @Transactional
    public void markUsed(SignupInvitation invitation, User user) {
        invitation.setUsedAt(Instant.now());
        invitation.setUser(user);
        invitationRepository.save(invitation);
    }

    /**
     * Reads an invitation link for the sign-up page.
     *
     * @param token the link's value
     * @return the address invited and when the link stops working
     * @throws ApiException 410 for a link that is unknown, expired, used or
     *         cancelled, with the same message for each
     */
    @Transactional(readOnly = true)
    public InvitationPreview preview(String token) {
        SignupInvitation invitation = findLive(token).orElseThrow(this::invalidLink);
        return new InvitationPreview(invitation.getEmail(), invitation.getExpiresAt());
    }

    /**
     * Every invitation sent, used ones included: the record of who let whom
     * in.
     *
     * @param actorId an administrator
     * @return the invitations, newest first
     * @throws ApiException 403 unless the actor is an administrator
     */
    @Transactional(readOnly = true)
    public List<SignupInvitationResponse> list(UUID actorId) {
        accountService.requireAdmin(actorId);
        Instant now = Instant.now();
        return invitationRepository.findAllNewestFirst().stream()
                .map(i -> SignupInvitationResponse.from(i, now))
                .toList();
    }

    /**
     * Mails an address a link to create its account. An earlier link for
     * the same address that was not used stops working: the new mail is
     * the one to follow.
     *
     * @param actorId an administrator
     * @param request the address
     * @return the invitation
     * @throws ApiException 403 unless the actor is an administrator; 409 if
     *         an account already uses the address
     */
    @Transactional
    public SignupInvitationResponse invite(UUID actorId, CreateSignupInvitationRequest request) {
        accountService.requireAdmin(actorId);
        User admin = userRepository.findById(actorId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "error.account.notFound"));
        String email = request.email().trim().toLowerCase(Locale.ROOT);

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ApiException(HttpStatus.CONFLICT, "error.signup.alreadyRegistered", "email");
        }

        invitationRepository.deleteAll(invitationRepository.findAllByEmailAndUsedAtIsNull(email));
        invitationRepository.flush();

        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String secret = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);

        SignupInvitation invitation = new SignupInvitation();
        invitation.setEmail(email);
        invitation.setTokenHash(encoder.encode(secret));
        invitation.setInvitedBy(admin);
        invitation.setCreatedAt(Instant.now());
        invitation.setExpiresAt(invitation.getCreatedAt().plus(lifetime));
        invitationRepository.saveAndFlush(invitation);

        mailService.sendSignupInvitation(
                email,
                admin.getUsername(),
                invitation.getId() + "." + secret,
                lifetime.toDays(),
                Texts.current()
        );

        return SignupInvitationResponse.from(invitation, Instant.now());
    }

    /**
     * Withdraws an invitation that was not used: its link stops working.
     * A used one stays, as the record of who let the account in.
     *
     * @param actorId an administrator
     * @param invitationId the invitation
     * @throws ApiException 403 unless the actor is an administrator; 404 if
     *         it does not exist; 409 if it was used
     */
    @Transactional
    public void cancel(UUID actorId, UUID invitationId) {
        accountService.requireAdmin(actorId);
        SignupInvitation invitation = invitationRepository.findById(invitationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "error.signup.notFound"));
        if (invitation.getUsedAt() != null) {
            throw new ApiException(HttpStatus.CONFLICT, "error.signup.alreadyUsed");
        }
        invitationRepository.delete(invitation);
    }

    private Optional<SignupInvitation> findLive(String value) {
        int dot = value == null ? -1 : value.indexOf('.');
        if (dot <= 0) {
            return Optional.empty();
        }
        UUID id;
        try {
            id = UUID.fromString(value.substring(0, dot));
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        return invitationRepository.findById(id)
                .filter(i -> i.statusAt(now) == SignupInvitationStatus.PENDING)
                .filter(i -> encoder.matches(value.substring(dot + 1), i.getTokenHash()));
    }

    private ApiException invalidLink() {
        return new ApiException(HttpStatus.GONE, "error.signup.invalidLink");
    }
}
