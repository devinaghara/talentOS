package com.talentOS.talentos.application.dto;

import java.util.Map;
import java.util.UUID;

import com.talentOS.talentos.application.entity.ApplicationStage;

/** Counts per stage for one job. Every stage is present (0 when empty), in pipeline order. */
public record PipelineResponse(UUID jobId, Map<ApplicationStage, Long> stages, long active, long total) {
}
