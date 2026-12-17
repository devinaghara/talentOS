package com.talentOS.talentos.application.dto;

import java.time.Instant;
import java.util.UUID;

import com.talentOS.talentos.application.entity.ApplicationStage;

public record StageChangeResponse(
        ApplicationStage fromStage,
        ApplicationStage toStage,
        String reason,
        UUID changedByUserId,
        Instant changedAt
) {
}
