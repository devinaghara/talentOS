package com.talentOS.talentos.common.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.RepeatedTest;

class TimeConfigTest {

    @RepeatedTest(20)
    void clockHasMicrosecondPrecisionLikePostgres() {
        Clock clock = new TimeConfig().clock();

        Instant now = clock.instant();

        assertThat(now.getNano() % 1_000).isZero();
    }
}
