package com.talentOS.talentos.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * "Send me a link" (resend verification / forgot password). Only presence and size are validated:
 * the answer is always 202, whatever the address.
 */
public record EmailAddressRequest(

        @Schema(example = "asha@acme.com")
        @NotBlank(message = "Email is required")
        @Size(max = 254, message = "Email must be at most 254 characters")
        String email
) {
}
