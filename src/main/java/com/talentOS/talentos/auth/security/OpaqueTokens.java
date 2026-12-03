package com.talentOS.talentos.auth.security;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

/**
 * Random bearer secrets (refresh tokens, email links) and their storage hash. Shared so every opaque
 * token in TalentOS has the same strength and the same "store only the hash" rule.
 */
public final class OpaqueTokens {

    private static final int TOKEN_BYTES = 32; // 256 bits: guessing is impossible, not just hard
    private static final SecureRandom RANDOM = new SecureRandom(); // thread-safe; cryptographically strong

    private OpaqueTokens() {
    }

    /** URL-safe Base64 without padding (43 chars), so it can go into a link's query string unchanged. */
    public static String generate() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /**
     * SHA-256 (not BCrypt) is right here: the input is 256 random bits, so brute force is impossible,
     * and a fast deterministic hash lets us look the token up by its hash.
     */
    public static String sha256(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}
