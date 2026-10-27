package com.talentOS.talentos.common.security;

import java.time.Duration;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Typed view of the {@code talentos.security.jwt.*} settings in application.yml.
 * {@code @Validated} makes startup fail if a value is missing, instead of failing on the first login.
 */
@Validated
@ConfigurationProperties(prefix = "talentos.security.jwt")
public record JwtProperties(
        @NotBlank String secret,
        @NotBlank String issuer,
        @NotNull Duration accessTokenTtl,
        @NotNull Duration refreshTokenTtl
) {

    /** Excludes the secret so it can never end up in logs via toString(). */
    @Override
    public String toString() {
        return "JwtProperties[issuer=%s, accessTokenTtl=%s, refreshTokenTtl=%s, secret=***]"
                .formatted(issuer, accessTokenTtl, refreshTokenTtl);
    }
}
