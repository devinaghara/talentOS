package com.talentOS.talentos.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.user.UserCredentialRules;

public record PasswordResetConfirmRequest(

        @Schema(example = "q3Vx0m7p1bW2...", description = "The token from the link in the email")
        @NotBlank(message = "Token is required")
        @Size(max = 128, message = "Token must be at most 128 characters")
        String token,

        @Schema(example = "a-new-long-passphrase", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank(message = "New password is required")
        @Size(min = UserCredentialRules.PASSWORD_MIN_LENGTH, max = UserCredentialRules.PASSWORD_MAX_BYTES,
                message = "Password must be between 8 and 72 characters")
        String newPassword
) {

    @Override
    public String toString() {
        return "PasswordResetConfirmRequest[token=***, newPassword=***]";
    }
}
