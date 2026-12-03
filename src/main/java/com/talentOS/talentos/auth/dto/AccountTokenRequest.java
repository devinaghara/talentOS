package com.talentOS.talentos.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** The {@code token} query parameter from an emailed link, posted back by the web app. */
public record AccountTokenRequest(

        @Schema(example = "q3Vx0m7p1bW2...", description = "The token from the link in the email")
        @NotBlank(message = "Token is required")
        @Size(max = 128, message = "Token must be at most 128 characters")
        String token
) {

    @Override
    public String toString() {
        return "AccountTokenRequest[token=***]";
    }
}
