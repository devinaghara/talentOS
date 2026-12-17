package com.talentos.auth.web;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.talentos.auth.config.RefreshCookieProperties;

/**
 * Builds the {@code Set-Cookie} header that carries the refresh token.
 *
 * <ul>
 *   <li><b>HttpOnly</b>: page JavaScript (and so an XSS payload) can never read it.</li>
 *   <li><b>SameSite=Strict</b>: the browser does not attach it to requests started by another site,
 *       which is the CSRF protection for /auth/refresh and /auth/logout (the only endpoints that read it).</li>
 *   <li><b>Path=/api/v1/auth</b>: it is not sent along with every other API call.</li>
 *   <li><b>Secure</b>: HTTPS only (configurable for local http development).</li>
 * </ul>
 */
@Component
@EnableConfigurationProperties(RefreshCookieProperties.class)
public class RefreshTokenCookie {

    /** Constant because {@code @CookieValue} needs a compile-time name. */
    public static final String NAME = "talentos_refresh";
    static final String PATH = "/api/v1/auth";

    private final RefreshCookieProperties properties;
    private final Clock clock;

    public RefreshTokenCookie(RefreshCookieProperties properties, Clock clock) {
        this.properties = properties;
        this.clock = clock;
    }

    /** The cookie lives exactly as long as the token: the browser drops it when the token would expire anyway. */
    public String issue(String refreshToken, Instant expiresAt) {
        Duration maxAge = Duration.between(clock.instant(), expiresAt);
        return base(refreshToken).maxAge(maxAge.isNegative() ? Duration.ZERO : maxAge).build().toString();
    }

    /** Same name, path and attributes with Max-Age=0: the browser deletes its copy. */
    public String clear() {
        return base("").maxAge(Duration.ZERO).build().toString();
    }

    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(properties.secure())
                .sameSite("Strict")
                .path(PATH);
    }
}
