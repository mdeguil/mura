package io.mura.signup.dto;

import java.time.Instant;

/**
 * An invitation link, read by the sign-up page so it can fill in the
 * address the account has to use.
 *
 * @param email the address invited
 * @param expiresAt when the link stops working
 */
public record InvitationPreview(String email, Instant expiresAt) {}
