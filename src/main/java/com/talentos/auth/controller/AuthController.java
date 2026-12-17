package com.talentos.auth.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.talentos.auth.dto.AuthResponse;
import com.talentos.auth.dto.CurrentUserResponse;
import com.talentos.auth.dto.LoginRequest;
import com.talentos.auth.dto.RegisterRequest;
import com.talentos.auth.dto.RegistrationResponse;
import com.talentos.auth.service.AuthService;
import com.talentos.auth.service.InvalidRefreshTokenException;
import com.talentos.auth.service.IssuedSession;
import com.talentos.auth.web.RefreshTokenCookie;
import com.talentos.common.exception.ApiErrorResponse;
import com.talentos.common.security.AuthenticatedUser;
import com.talentos.common.tenant.TenantContext;

@Tag(name = "Auth", description = "Registration, login, token refresh and logout")
@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final TenantContext tenantContext;
    private final RefreshTokenCookie refreshTokenCookie;

    public AuthController(AuthService authService, TenantContext tenantContext, RefreshTokenCookie refreshTokenCookie) {
        this.authService = authService;
        this.tenantContext = tenantContext;
        this.refreshTokenCookie = refreshTokenCookie;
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

    @Operation(summary = "Log in with email and password",
            description = "The access token is in the body. The refresh token is set as the HttpOnly, SameSite=Strict "
                    + "cookie `" + RefreshTokenCookie.NAME + "` (path /api/v1/auth): page JavaScript cannot read it.")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "Access token issued; refresh token set as a cookie")
    @ApiResponse(responseCode = "401", description = "Invalid email or password (same message for every failure reason)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "403", description = "EMAIL_NOT_VERIFIED: password correct, email not verified yet",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "400", description = "Validation failed (one entry per invalid field)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request) {
        return withCookie(tenantContext.runAsRoot(() -> authService.login(request)));
    }

    @Operation(summary = "Exchange the refresh-token cookie for a new access token (the cookie is rotated too)",
            description = "No body. The browser sends the `" + RefreshTokenCookie.NAME + "` cookie automatically; "
                    + "the old refresh token stops working.")
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "New access token; rotated refresh token set as a cookie")
    @ApiResponse(responseCode = "401", description = "Cookie missing, or refresh token invalid, expired, revoked or reused",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(
            @Parameter(hidden = true) @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
        if (!looksLikeAToken(refreshToken)) {
            throw new InvalidRefreshTokenException();
        }
        return withCookie(tenantContext.runAsRoot(() -> authService.refresh(refreshToken)));
    }

    @Operation(summary = "Log out: revoke this session's refresh tokens")
    @SecurityRequirements
    @ApiResponse(responseCode = "204", description = "Logged out and cookie cleared (also when there was no valid cookie)")
    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @Parameter(hidden = true) @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
        if (looksLikeAToken(refreshToken)) {
            tenantContext.runAsRoot(() -> authService.logout(refreshToken));
        }
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, refreshTokenCookie.clear()).build();
    }

    private ResponseEntity<AuthResponse> withCookie(IssuedSession session) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.issue(session.refreshToken(), session.refreshTokenExpiresAt()))
                .body(session.response());
    }

    /** Cheap shape check before any database work (our tokens are ~43 characters). */
    private static boolean looksLikeAToken(String value) {
        return value != null && !value.isBlank() && value.length() <= 200;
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
