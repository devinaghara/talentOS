package com.talentOS.talentos.common.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides a single injectable time source so code never calls Instant.now() directly.
 * Tests can supply a fixed Clock to make time-dependent behavior deterministic.
 */
@Configuration
public class TimeConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
