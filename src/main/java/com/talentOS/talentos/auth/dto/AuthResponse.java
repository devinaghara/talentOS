package com.talentOS.talentos.auth.dto;

import java.time.Instant;

/**
 * Returned by register, login and refresh. Field names follow OAuth2 conventions
 * (tokenType "Bearer", expiresIn in seconds) so clients and tools recognise them.
 */
public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        String refreshToken,
        Instant refreshTokenExpiresAt
) {

    @Override
    public String toString() {
        return "AuthResponse[tokenType=%s, expiresIn=%d, accessToken=***, refreshToken=***]".formatted(tokenType, expiresIn);
    }
}
