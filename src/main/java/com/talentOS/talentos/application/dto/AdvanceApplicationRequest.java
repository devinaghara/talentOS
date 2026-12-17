package com.talentOS.talentos.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.application.entity.ApplicationStage;
import com.talentOS.talentos.application.entity.ApplicationStageChange;

/** {@code stage} is the stage the caller expects to move TO: a guard against double clicks and stale screens. */
public record AdvanceApplicationRequest(

        @Schema(example = "SCREENING")
        @NotNull(message = "stage is required: the stage you are moving the application to")
        ApplicationStage stage,

        @Size(max = ApplicationStageChange.REASON_MAX_LENGTH, message = "Note must be at most 500 characters")
        String note
) {
}
