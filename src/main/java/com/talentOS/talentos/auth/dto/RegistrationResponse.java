package com.talentOS.talentos.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** Registration succeeded, but there is no session yet: the owner must verify their email first. */
public record RegistrationResponse(

        @Schema(example = "asha@acme.com", description = "Where the verification link was sent")
        String email,

        @Schema(example = "VERIFY_EMAIL", description = "What the client should show next")
        String nextStep,

        @Schema(example = "We sent a verification link to asha@acme.com. Verify your email, then log in.")
        String message
) {

    public static RegistrationResponse verificationPending(String email) {
        return new RegistrationResponse(email, "VERIFY_EMAIL",
                "We sent a verification link to %s. Verify your email, then log in.".formatted(email));
    }
}
