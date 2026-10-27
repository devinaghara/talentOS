package com.talentOS.talentos.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Only presence/size is validated: login must not reveal anything about which accounts exist. */
public record LoginRequest(

        @Schema(example = "asha@acme.com")
        @NotBlank(message = "Email is required")
        @Size(max = 254, message = "Email must be at most 254 characters")
        String email,

        @Schema(example = "correct-horse-battery", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank(message = "Password is required")
        @Size(max = 256, message = "Password must be at most 256 characters")
        String password
) {

    @Override
    public String toString() {
        return "LoginRequest[email=%s, password=***]".formatted(email);
    }
}
