package com.talentOS.talentos.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.talentOS.talentos.auth.dto.AccountTokenRequest;
import com.talentOS.talentos.auth.dto.EmailAddressRequest;
import com.talentOS.talentos.auth.dto.PasswordResetConfirmRequest;
import com.talentOS.talentos.auth.service.EmailVerificationService;
import com.talentOS.talentos.auth.service.PasswordResetService;
import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.tenant.TenantContext;

/**
 * The flows behind emailed links. All public (the caller is not logged in) and all run as ROOT, for the same
 * reason as login: the user is found by email or by token, across organizations, before any tenant is known.
 *
 * <p>Every endpoint is POST, even "verify": a GET link that changed state would be triggered by mail
 * scanners and link previews that open URLs automatically, and it would leave the token in browser
 * history and server logs. The link opens the web app, which POSTs the token here.
 */
@Tag(name = "Auth", description = "Registration, login, token refresh and logout")
@RestController
@RequestMapping("/api/v1/auth")
public class AccountEmailController {

    private final EmailVerificationService emailVerificationService;
    private final PasswordResetService passwordResetService;
    private final TenantContext tenantContext;

    public AccountEmailController(EmailVerificationService emailVerificationService,
                                  PasswordResetService passwordResetService, TenantContext tenantContext) {
        this.emailVerificationService = emailVerificationService;
        this.passwordResetService = passwordResetService;
        this.tenantContext = tenantContext;
    }

    @Operation(summary = "Verify an email address with the token from the verification link")
    @SecurityRequirements
    @ApiResponse(responseCode = "204", description = "Email verified; the user can now log in")
    @ApiResponse(responseCode = "400", description = "INVALID_ACCOUNT_TOKEN (unknown, expired, used or superseded link) or validation error",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/verify-email")
    public ResponseEntity<Void> verifyEmail(@Valid @RequestBody AccountTokenRequest request) {
        tenantContext.runAsRoot(() -> emailVerificationService.verify(request.token()));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Send a new verification link",
            description = "Always 202, whether or not the address belongs to an unverified account (no account discovery).")
    @SecurityRequirements
    @ApiResponse(responseCode = "202", description = "If the account exists and is unverified, a new link is on its way")
    @ApiResponse(responseCode = "400", description = "Validation failed (one entry per invalid field)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/verify-email/resend")
    public ResponseEntity<Void> resendVerification(@Valid @RequestBody EmailAddressRequest request) {
        tenantContext.runAsRoot(() -> emailVerificationService.resend(request.email()));
        return ResponseEntity.accepted().build();
    }

    @Operation(summary = "Forgot password: email a reset link",
            description = "Always 202, whether or not the address belongs to an account (no account discovery).")
    @SecurityRequirements
    @ApiResponse(responseCode = "202", description = "If the account exists, a reset link is on its way")
    @ApiResponse(responseCode = "400", description = "Validation failed (one entry per invalid field)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/password-reset")
    public ResponseEntity<Void> requestPasswordReset(@Valid @RequestBody EmailAddressRequest request) {
        tenantContext.runAsRoot(() -> passwordResetService.request(request.email()));
        return ResponseEntity.accepted().build();
    }

    @Operation(summary = "Set a new password with the token from the reset link",
            description = "Also verifies the email and signs the user out on every device.")
    @SecurityRequirements
    @ApiResponse(responseCode = "204", description = "Password changed; log in with the new password")
    @ApiResponse(responseCode = "400", description = "INVALID_ACCOUNT_TOKEN, or the new password is invalid",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/password-reset/confirm")
    public ResponseEntity<Void> confirmPasswordReset(@Valid @RequestBody PasswordResetConfirmRequest request) {
        tenantContext.runAsRoot(() -> passwordResetService.confirm(request.token(), request.newPassword()));
        return ResponseEntity.noContent().build();
    }
}
