package io.mura.signup.dto;

import io.mura.signup.SignupInvitation;
import io.mura.signup.SignupInvitationStatus;

import java.time.Instant;
import java.util.UUID;

/**
 * An invitation to create an account, as administrators see it.
 *
 * @param id the invitation
 * @param email the address invited
 * @param status pending, used or expired
 * @param invitedBy the username of the administrator who sent it, or null
 *        if that account is gone
 * @param createdAt when it was sent
 * @param expiresAt when it stops working
 * @param usedAt when the account was created, or null
 * @param username the account it created, or null if unused or the account
 *        is gone
 */
public record SignupInvitationResponse(
        UUID id,
        String email,
        SignupInvitationStatus status,
        String invitedBy,
        Instant createdAt,
        Instant expiresAt,
        Instant usedAt,
        String username
) {
    /**
     * Reads an invitation.
     *
     * @param invitation the invitation
     * @param now the moment its status is judged by
     * @return what administrators see of it
     */
    public static SignupInvitationResponse from(SignupInvitation invitation, Instant now) {
        return new SignupInvitationResponse(
                invitation.getId(),
                invitation.getEmail(),
                invitation.statusAt(now),
                invitation.getInvitedBy() == null ? null : invitation.getInvitedBy().getUsername(),
                invitation.getCreatedAt(),
                invitation.getExpiresAt(),
                invitation.getUsedAt(),
                invitation.getUser() == null ? null : invitation.getUser().getUsername()
        );
    }
}
