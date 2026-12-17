package com.talentos.auth.service;

import java.time.Instant;

import com.talentos.auth.dto.AuthResponse;

/**
 * What login and refresh produce: the JSON body (access token) plus the refresh token, which the
 * controller puts in an HttpOnly cookie instead of the body.
 */
public record IssuedSession(AuthResponse response, String refreshToken, Instant refreshTokenExpiresAt) {

    @Override
    public String toString() {
        return "IssuedSession[response=%s, refreshToken=***]".formatted(response);
    }
}
