package io.mura.signup.dto;

import io.mura.signup.RegistrationMode;

/**
 * What the sign-up page needs to know before showing its form.
 *
 * @param mode whether anyone may register, or only with an invitation
 */
public record RegistrationInfo(RegistrationMode mode) {}
