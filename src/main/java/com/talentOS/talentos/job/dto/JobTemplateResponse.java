package com.talentOS.talentos.job.dto;

import java.time.Instant;
import java.util.UUID;

/** {@code job} has the same shape as the body of POST /api/v1/jobs, so a client can pre-fill its job form with it. */
public record JobTemplateResponse(
        UUID id,
        UUID organizationId,
        String name,
        JobRequest job,
        Instant createdAt,
        Instant updatedAt
) {
}
