package io.mura.signup.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.Locale;

/**
 * Inviting someone to create an account.
 *
 * @param email the address the account will have to use, trimmed and
 *        lowercased
 */
public record CreateSignupInvitationRequest(
        @NotBlank(message = "{validation.invite.emailRequired}")
        @Email(message = "{validation.email.thisInvalid}")
        @Size(max = 255, message = "{validation.email.tooLong}")
        String email
) {
    /** Normalises the address before it is checked, as registration does. */
    public CreateSignupInvitationRequest {
        email = email == null ? null : email.trim().toLowerCase(Locale.ROOT);
    }
}
