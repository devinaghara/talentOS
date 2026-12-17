package com.talentOS.talentos.application.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Parameter;

import com.talentOS.talentos.application.entity.ApplicationStage;

/** Optional filters for GET /api/v1/applications, combined with AND. */
public record ApplicationSearchCriteria(
        @Parameter(description = "Only applications to this job") UUID jobId,
        @Parameter(description = "Only applications of this candidate") UUID candidateId,
        @Parameter(description = "Only applications in this stage") ApplicationStage stage,
        @Parameter(description = "true = still in the pipeline; false = HIRED, REJECTED or WITHDRAWN") Boolean active
) {
}
