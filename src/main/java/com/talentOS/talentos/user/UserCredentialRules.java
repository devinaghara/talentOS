package com.talentOS.talentos.user;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.ErrorCode;

/** Email normalization and password rules shared by registration, user management and login. */
public final class UserCredentialRules {

    public static final int PASSWORD_MIN_LENGTH = 8;
    /** BCrypt only uses the first 72 BYTES of a password; longer input is rejected rather than silently truncated. */
    public static final int PASSWORD_MAX_BYTES = 72;

    private UserCredentialRules() {
    }

    /** "  Jane.Doe@Example.COM " → "jane.doe@example.com". ROOT locale avoids e.g. Turkish 'I' surprises. */
    public static String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }

    /**
     * Length in characters is checked by @Size on the DTO; this checks the byte length,
     * because non-ASCII characters take 2-4 bytes each in UTF-8.
     */
    public static void requireValidPassword(String rawPassword) {
        if (rawPassword.getBytes(StandardCharsets.UTF_8).length > PASSWORD_MAX_BYTES) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "Password is too long (maximum 72 bytes)");
        }
    }
}
