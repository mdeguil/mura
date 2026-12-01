package io.mura.signup;

import io.mura.signup.dto.CreateSignupInvitationRequest;
import io.mura.signup.dto.SignupInvitationResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * The invitations to create an account, for administrators, under
 * {@code /api/admin/signup-invitations}. Every route answers 403 to anyone
 * else; the rules are in {@link SignupInvitationService}.
 */
@RestController
@RequestMapping("/api/admin/signup-invitations")
@RequiredArgsConstructor
public class SignupInvitationController {

    private final SignupInvitationService service;

    /**
     * {@code GET /api/admin/signup-invitations}: every invitation sent.
     *
     * @param userId the signed-in administrator
     * @return 200 with the invitations, newest first
     */
    @GetMapping
    public ResponseEntity<List<SignupInvitationResponse>> list(@AuthenticationPrincipal UUID userId) {
        return ResponseEntity.ok(service.list(userId));
    }

    /**
     * {@code POST /api/admin/signup-invitations}: mails an address a link to
     * create its account.
     *
     * @param userId the signed-in administrator
     * @param request the address
     * @return 201 with the invitation
     * @see SignupInvitationService#invite(UUID, CreateSignupInvitationRequest)
     */
    @PostMapping
    public ResponseEntity<SignupInvitationResponse> invite(
            @AuthenticationPrincipal UUID userId,
            @Valid @RequestBody CreateSignupInvitationRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.invite(userId, request));
    }

    /**
     * {@code DELETE /api/admin/signup-invitations/{id}}: withdraws an
     * invitation that was not used.
     *
     * @param userId the signed-in administrator
     * @param id the invitation
     * @return 204
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> cancel(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
        service.cancel(userId, id);
        return ResponseEntity.noContent().build();
    }
}
