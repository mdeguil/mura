package io.mura.signup.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Reading an invitation link.
 *
 * @param token what the link carried, {@code <invitation id>.<secret>}
 */
public record ReadInvitationRequest(
        @NotBlank(message = "{validation.signup.tokenRequired}")
        String token
) {}
