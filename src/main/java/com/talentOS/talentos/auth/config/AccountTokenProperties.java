package com.talentOS.talentos.auth.config;

import java.time.Duration;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import com.talentOS.talentos.auth.entity.AccountTokenPurpose;

/** Typed view of {@code talentos.security.account-tokens.*}. */
@Validated
@ConfigurationProperties(prefix = "talentos.security.account-tokens")
public record AccountTokenProperties(
        @NotNull Duration emailVerificationTtl,
        @NotNull Duration passwordResetTtl,
        @NotNull Duration resendCooldown
) {

    public Duration ttl(AccountTokenPurpose purpose) {
        return switch (purpose) {
            case EMAIL_VERIFICATION -> emailVerificationTtl;
            case PASSWORD_RESET -> passwordResetTtl;
        };
    }
}
