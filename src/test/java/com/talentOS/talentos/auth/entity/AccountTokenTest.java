package com.talentOS.talentos.auth.entity;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;

import org.junit.jupiter.api.Test;

/** The validity rule of an emailed link, without Spring or a database. */
class AccountTokenTest {

    private static final Instant ISSUED = Instant.parse("2026-12-03T10:00:00Z");
    private static final Instant EXPIRES = ISSUED.plusSeconds(30 * 60);

    private final AccountToken token = new AccountToken(null, AccountTokenPurpose.PASSWORD_RESET, "hash", EXPIRES);

    @Test
    void usableBeforeExpiryForItsOwnPurpose() {
        assertThat(token.isUsable(AccountTokenPurpose.PASSWORD_RESET, EXPIRES.minusSeconds(1))).isTrue();
    }

    @Test
    void expiresExactlyAtExpiresAt() {
        assertThat(token.isUsable(AccountTokenPurpose.PASSWORD_RESET, EXPIRES)).isFalse();
    }

    @Test
    void neverUsableForAnotherPurpose() {
        assertThat(token.isUsable(AccountTokenPurpose.EMAIL_VERIFICATION, ISSUED)).isFalse();
    }

    @Test
    void notUsableOnceUsed() {
        token.markUsed(ISSUED.plusSeconds(60));
        assertThat(token.isUsable(AccountTokenPurpose.PASSWORD_RESET, ISSUED.plusSeconds(120))).isFalse();
    }
}
