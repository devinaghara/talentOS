package com.talentOS.talentos.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Body of POST /auth/refresh and POST /auth/logout. */
public record RefreshTokenRequest(

        @NotBlank(message = "Refresh token is required")
        @Size(max = 200, message = "Refresh token is invalid")
        String refreshToken
) {

    @Override
    public String toString() {
        return "RefreshTokenRequest[refreshToken=***]";
    }
}
