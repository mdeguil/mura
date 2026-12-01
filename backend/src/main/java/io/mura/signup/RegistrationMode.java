package io.mura.signup;

import java.util.Locale;

/**
 * Who may create an account, as the operator set it in
 * {@code MURA_REGISTRATION}.
 */
public enum RegistrationMode {

    /** Anyone who reaches the sign-up page. */
    OPEN,

    /**
     * Only whoever holds a link an administrator mailed, and the address in
     * {@code MURA_ADMIN_EMAIL}, so a new instance can still get its first
     * administrator.
     */
    INVITATION;

    /**
     * Reads the setting. Anything but {@code invitation} (in any case,
     * around any spaces) leaves registration open, as it was before the
     * setting existed; the backend says so in its log at startup.
     *
     * @param value the setting, possibly empty
     * @return the mode
     */
    public static RegistrationMode parse(String value) {
        String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return v.equals("invitation") ? INVITATION : OPEN;
    }

    /**
     * Whether the value is one the operator could have meant.
     *
     * @param value the setting, possibly empty
     * @return true for an empty value, {@code open} or {@code invitation}
     */
    public static boolean isKnown(String value) {
        String v = value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
        return v.isEmpty() || v.equals("open") || v.equals("invitation");
    }
}
