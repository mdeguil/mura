package io.mura.signup;

import io.mura.admin.AccountService;
import io.mura.admin.FirstAdministrator;
import io.mura.common.exception.ApiException;
import io.mura.mail.MailService;
import io.mura.member.User;
import io.mura.member.UserRepository;
import io.mura.signup.dto.CreateSignupInvitationRequest;
import io.mura.signup.dto.SignupInvitationResponse;
import io.mura.support.Fixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SignupInvitationServiceTest {

    @Mock
    private SignupInvitationRepository invitationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private AccountService accountService;
    @Mock
    private MailService mailService;
    @Mock
    private PasswordEncoder encoder;

    private User admin;
    private SignupInvitation bobs;

    @BeforeEach
    void setUp() {
        admin = Fixtures.admin("root");
        bobs = new SignupInvitation();
        bobs.setId(UUID.randomUUID());
        bobs.setEmail("bob@mura.test");
        bobs.setTokenHash("$hash");
        bobs.setInvitedBy(admin);
        bobs.setCreatedAt(Instant.now());
        bobs.setExpiresAt(Instant.now().plus(Duration.ofDays(14)));
        when(invitationRepository.findById(bobs.getId())).thenReturn(Optional.of(bobs));
        when(encoder.matches("secret", "$hash")).thenReturn(true);
        when(userRepository.findById(admin.getId())).thenReturn(Optional.of(admin));
    }

    private SignupInvitationService service(String mode) {
        return new SignupInvitationService(
                invitationRepository, userRepository, accountService,
                new FirstAdministrator(userRepository, "root@mura.test"),
                mailService, encoder, mode, 14);
    }

    private String link() {
        return bobs.getId() + ".secret";
    }

    private static HttpStatus statusOf(Throwable e) {
        return ((ApiException) e).getStatus();
    }

    @Test
    void theModeIsOpenUnlessInvitationIsAskedFor() {
        assertThat(service("").mode()).isEqualTo(RegistrationMode.OPEN);
        assertThat(service("open").mode()).isEqualTo(RegistrationMode.OPEN);
        assertThat(service("nonsense").mode()).isEqualTo(RegistrationMode.OPEN);
        assertThat(service(null).mode()).isEqualTo(RegistrationMode.OPEN);
        assertThat(service(" Invitation ").mode()).isEqualTo(RegistrationMode.INVITATION);
        assertThat(service("invitation").info().mode()).isEqualTo(RegistrationMode.INVITATION);
    }

    @Test
    void openRegistrationLetsAnyoneIn() {
        assertThat(service("open").admit("carol@mura.test", null)).isEmpty();
    }

    @Test
    void openRegistrationStillUsesAValidInvitationForTheSameAddress() {
        assertThat(service("open").admit("bob@mura.test", link())).contains(bobs);
        assertThat(service("open").admit("carol@mura.test", link())).isEmpty();
        assertThat(service("open").admit("bob@mura.test", "garbage")).isEmpty();
    }

    @Test
    void byInvitationAStrangerIsRefused() {
        assertThatThrownBy(() -> service("invitation").admit("carol@mura.test", null))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> service("invitation").admit("carol@mura.test", " "))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void byInvitationTheAdministratorAddressNeedsNone() {
        assertThat(service("invitation").admit("root@mura.test", null)).isEmpty();
    }

    @Test
    void byInvitationAValidLinkForTheSameAddressLetsIn() {
        assertThat(service("invitation").admit("bob@mura.test", link())).contains(bobs);
    }

    @Test
    void byInvitationALinkOnlyWorksForTheAddressItWasSentTo() {
        assertThatThrownBy(() -> service("invitation").admit("carol@mura.test", link()))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(e.getField()).isEqualTo("email");
                });
    }

    @Test
    void byInvitationAForgedExpiredOrUsedLinkIsGone() {
        SignupInvitationService service = service("invitation");

        assertThatThrownBy(() -> service.admit("bob@mura.test", bobs.getId() + ".forged"))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.GONE));
        assertThatThrownBy(() -> service.admit("bob@mura.test", "not-a-uuid.secret"))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.GONE));
        assertThatThrownBy(() -> service.admit("bob@mura.test", UUID.randomUUID() + ".secret"))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.GONE));

        bobs.setExpiresAt(Instant.now().minusSeconds(1));
        assertThatThrownBy(() -> service.admit("bob@mura.test", link()))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.GONE));

        bobs.setExpiresAt(Instant.now().plus(Duration.ofDays(1)));
        bobs.setUsedAt(Instant.now());
        assertThatThrownBy(() -> service.admit("bob@mura.test", link()))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.GONE));
        assertThatThrownBy(() -> service.preview(link()))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.GONE));
    }

    @Test
    void markingUsedRecordsTheAccount() {
        User bob = Fixtures.user("bob");

        service("invitation").markUsed(bobs, bob);

        assertThat(bobs.getUsedAt()).isNotNull();
        assertThat(bobs.getUser()).isSameAs(bob);
        assertThat(bobs.statusAt(Instant.now())).isEqualTo(SignupInvitationStatus.USED);
        verify(invitationRepository).save(bobs);
    }

    @Test
    void theLinkPreviewGivesTheAddress() {
        assertThat(service("invitation").preview(link()).email()).isEqualTo("bob@mura.test");
    }

    @Test
    void invitingMailsALinkCarryingTheIdAndASecretStoredHashed() {
        when(encoder.encode(anyString())).thenReturn("$new");

        SignupInvitationResponse response = service("invitation")
                .invite(admin.getId(), new CreateSignupInvitationRequest(" Carol@Mura.TEST "));

        ArgumentCaptor<SignupInvitation> saved = ArgumentCaptor.forClass(SignupInvitation.class);
        verify(invitationRepository).saveAndFlush(saved.capture());
        SignupInvitation invitation = saved.getValue();
        assertThat(invitation.getEmail()).isEqualTo("carol@mura.test");
        assertThat(invitation.getTokenHash()).isEqualTo("$new");
        assertThat(invitation.getInvitedBy()).isSameAs(admin);
        assertThat(Duration.between(invitation.getCreatedAt(), invitation.getExpiresAt())).isEqualTo(Duration.ofDays(14));

        ArgumentCaptor<String> token = ArgumentCaptor.forClass(String.class);
        verify(mailService).sendSignupInvitation(
                eq("carol@mura.test"), eq("root"), token.capture(), eq(14L), any(Locale.class));
        assertThat(token.getValue()).startsWith(invitation.getId() + ".");
        String secret = token.getValue().substring(token.getValue().indexOf('.') + 1);
        verify(encoder).encode(secret);
        assertThat(secret).hasSizeGreaterThanOrEqualTo(40);

        assertThat(response.status()).isEqualTo(SignupInvitationStatus.PENDING);
        assertThat(response.invitedBy()).isEqualTo("root");
    }

    @Test
    void invitingAgainReplacesTheLinkNotUsedYet() {
        SignupInvitation older = new SignupInvitation();
        when(invitationRepository.findAllByEmailAndUsedAtIsNull("carol@mura.test")).thenReturn(List.of(older));

        service("invitation").invite(admin.getId(), new CreateSignupInvitationRequest("carol@mura.test"));

        verify(invitationRepository).deleteAll(List.of(older));
    }

    @Test
    void anAddressWithAnAccountIsNotInvited() {
        when(userRepository.existsByEmailIgnoreCase("bob@mura.test")).thenReturn(true);

        assertThatThrownBy(() -> service("invitation")
                .invite(admin.getId(), new CreateSignupInvitationRequest("bob@mura.test")))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.CONFLICT));
        verify(invitationRepository, never()).saveAndFlush(any());
        verify(mailService, never()).sendSignupInvitation(anyString(), anyString(), anyString(), anyLong(), any());
    }

    @Test
    void onlyAnAdministratorManagesInvitations() {
        UUID someone = UUID.randomUUID();
        doThrow(new ApiException(HttpStatus.FORBIDDEN, "error.admin.only")).when(accountService).requireAdmin(someone);
        SignupInvitationService service = service("invitation");

        assertThatThrownBy(() -> service.list(someone)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.invite(someone, new CreateSignupInvitationRequest("carol@mura.test")))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.cancel(someone, bobs.getId())).isInstanceOf(ApiException.class);
        verifyNoInteractions(mailService);
        verify(invitationRepository, never()).delete(any());
    }

    @Test
    void anUnusedInvitationCanBeCancelledAUsedOneStays() {
        SignupInvitationService service = service("invitation");

        service.cancel(admin.getId(), bobs.getId());
        verify(invitationRepository).delete(bobs);

        bobs.setUsedAt(Instant.now());
        assertThatThrownBy(() -> service.cancel(admin.getId(), bobs.getId()))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> service.cancel(admin.getId(), UUID.randomUUID()))
                .satisfies(e -> assertThat(statusOf(e)).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void theListShowsWhoInvitedWhomAndWhatBecameOfIt() {
        User bob = Fixtures.user("bob");
        bobs.setUsedAt(Instant.now());
        bobs.setUser(bob);
        SignupInvitation lapsed = new SignupInvitation();
        lapsed.setEmail("dan@mura.test");
        lapsed.setCreatedAt(Instant.now().minus(Duration.ofDays(20)));
        lapsed.setExpiresAt(Instant.now().minus(Duration.ofDays(6)));
        when(invitationRepository.findAllNewestFirst()).thenReturn(List.of(bobs, lapsed));

        List<SignupInvitationResponse> list = service("invitation").list(admin.getId());

        assertThat(list).extracting(SignupInvitationResponse::status)
                .containsExactly(SignupInvitationStatus.USED, SignupInvitationStatus.EXPIRED);
        assertThat(list.get(0).username()).isEqualTo("bob");
        assertThat(list.get(0).invitedBy()).isEqualTo("root");
        assertThat(list.get(1).invitedBy()).isNull();
    }
}
