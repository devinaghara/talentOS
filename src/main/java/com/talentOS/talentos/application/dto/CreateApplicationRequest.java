package com.talentOS.talentos.application.dto;

import java.util.UUID;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.application.entity.ApplicationStageChange;

public record CreateApplicationRequest(

        @NotNull(message = "candidateId is required")
        UUID candidateId,

        @NotNull(message = "jobId is required")
        UUID jobId,

        @Schema(description = "Optional note stored on the first history entry", example = "Referred by Arjun")
        @Size(max = ApplicationStageChange.REASON_MAX_LENGTH, message = "Note must be at most 500 characters")
        String note
) {
}
