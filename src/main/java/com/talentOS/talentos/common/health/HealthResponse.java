package com.talentOS.talentos.common.health;

import java.time.Instant;

public record HealthResponse(
        HealthStatus status,
        String service,
        HealthStatus database,
        Instant timestamp
) {
}
