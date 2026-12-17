package com.talentOS.talentos.application.dto;

import java.time.Instant;
import java.util.UUID;

import com.talentOS.talentos.application.entity.ApplicationStage;

/** One row of the pipeline: enough to render a card without loading the candidate's full profile. */
public record ApplicationResponse(
        UUID id,
        UUID organizationId,
        UUID candidateId,
        String candidateName,
        UUID jobId,
        String jobTitle,
        ApplicationStage stage,
        boolean active,
        Instant stageChangedAt,
        UUID createdByUserId,
        Instant appliedAt,
        Instant updatedAt
) {
}
