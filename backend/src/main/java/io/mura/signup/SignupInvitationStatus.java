package io.mura.signup;

/** Where an invitation to create an account stands. */
public enum SignupInvitationStatus {
    /** Mailed, not used yet, still valid. */
    PENDING,
    /** An account was created with it. */
    USED,
    /** Not used in time; the administrator can invite the address again. */
    EXPIRED
}
