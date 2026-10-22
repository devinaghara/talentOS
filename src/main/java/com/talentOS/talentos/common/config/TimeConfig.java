package com.talentOS.talentos.common.config;

import java.time.Clock;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides a single injectable time source so code never calls Instant.now() directly.
 * Tests can supply a fixed Clock to make time-dependent behavior deterministic.
 */
@Configuration
public class TimeConfig {

    /**
     * Ticks in microseconds to match PostgreSQL timestamp(6) precision. With the default nanosecond
     * clock, a value returned right after INSERT (…818576400Z) differs from the same value re-read
     * from the database (…818576Z).
     */
    @Bean
    public Clock clock() {
        return Clock.tick(Clock.systemUTC(), Duration.ofNanos(1_000));
    }
}
