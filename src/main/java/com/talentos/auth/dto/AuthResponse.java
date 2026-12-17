package com.talentos.auth.dto;

/**
 * Returned by login and refresh. Field names follow OAuth2 conventions (tokenType "Bearer",
 * expiresIn in seconds) so clients and tools recognise them.
 *
 * <p>The refresh token is deliberately NOT here: it travels only in the HttpOnly
 * {@code talentos_refresh} cookie, where page JavaScript cannot read it.
 */
public record AuthResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {

    @Override
    public String toString() {
        return "AuthResponse[tokenType=%s, expiresIn=%d, accessToken=***]".formatted(tokenType, expiresIn);
    }
}
