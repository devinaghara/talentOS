package com.talentOS.talentos.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.talentOS.talentos.auth.dto.AuthResponse;
import com.talentOS.talentos.auth.dto.CurrentUserResponse;
import com.talentOS.talentos.auth.dto.LoginRequest;
import com.talentOS.talentos.auth.dto.RefreshTokenRequest;
import com.talentOS.talentos.auth.dto.RegisterRequest;
import com.talentOS.talentos.auth.dto.RegistrationResponse;
import com.talentOS.talentos.auth.service.AuthService;
import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.tenant.TenantContext;

@Tag(name = "Auth", description = "Registration, login, token refresh and logout")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final TenantContext tenantContext;

    public AuthController(AuthService authService, TenantContext tenantContext) {
        this.authService = authService;
        this.tenantContext = tenantContext;
    }

    // register, login, refresh and logout run before the caller is authenticated, so there is no tenant yet,
    // and they must look users up across all organizations (by email or by refresh token). They are the only
    // flows that run as ROOT, and only through this explicit scope, entered BEFORE the service's
    // @Transactional method opens its Hibernate Session (the tenant is fixed when the Session opens).

    @Operation(summary = "Sign up: create an organization and its first ORG_ADMIN, and email a verification link",
            description = "No tokens are returned: the owner verifies their email (POST /auth/verify-email), then logs in.")
    @SecurityRequirements // public: no bearer token required
    @ApiResponse(responseCode = "201", description = "Organization and owner created; verification email on its way")
    @ApiResponse(responseCode = "409", description = "Email or organization slug already taken",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "400", description = "Validation failed (one entry per invalid field)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/register")
    public ResponseEntity<RegistrationResponse> register(@Valid @RequestBody RegisterRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tenantContext.runAsRoot(() -> authService.register(request)));
    }

    @Operation(summary = "Log in with email and password")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "Tokens issued")
    @ApiResponse(responseCode = "401", description = "Invalid email or password (same message for every failure reason)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "EMAIL_NOT_VERIFIED: password correct, email not verified yet",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "400", description = "Validation failed (one entry per invalid field)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/login")
    public AuthResponse login(@Valid @RequestBody LoginRequest request) {
        return tenantContext.runAsRoot(() -> authService.login(request));
    }

    @Operation(summary = "Exchange a refresh token for a new token pair (the old refresh token stops working)")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "New access and refresh token issued")
    @ApiResponse(responseCode = "401", description = "Refresh token invalid, expired, revoked or reused",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "400", description = "Validation failed (one entry per invalid field)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/refresh")
    public AuthResponse refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return tenantContext.runAsRoot(() -> authService.refresh(request.refreshToken()));
    }

    @Operation(summary = "Log out: revoke this session's refresh tokens")
    @SecurityRequirements
    @ApiResponse(responseCode = "204", description = "Logged out (also returned for unknown tokens)")
    @ApiResponse(responseCode = "400", description = "Validation failed (one entry per invalid field)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@Valid @RequestBody RefreshTokenRequest request) {
        tenantContext.runAsRoot(() -> authService.logout(request.refreshToken()));
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Who am I")
    @ApiResponse(responseCode = "200", description = "The caller and their organization")
    @ApiResponse(responseCode = "401", description = "Missing or invalid access token",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/me")
    public CurrentUserResponse me(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return authService.currentUser(currentUser);
    }
}
