package com.talentOS.talentos.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.application.entity.ApplicationStageChange;

/**
 * Body of /reject and /withdraw. The reason is visible to everyone who can see the application: keep it about the
 * job (skills, experience, availability), never about protected attributes such as age, gender or religion.
 */
public record StageReasonRequest(

        @Schema(example = "Needs more distributed-systems experience")
        @Size(max = ApplicationStageChange.REASON_MAX_LENGTH, message = "Reason must be at most 500 characters")
        String reason
) {
}
