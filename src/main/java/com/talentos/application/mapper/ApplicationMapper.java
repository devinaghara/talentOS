package com.talentos.application.mapper;

import com.talentos.application.dto.ApplicationDetailResponse;
import com.talentos.application.dto.ApplicationResponse;
import com.talentos.application.dto.StageChangeResponse;
import com.talentos.application.entity.Application;
import com.talentos.application.entity.ApplicationStageChange;

public final class ApplicationMapper {

    private ApplicationMapper() {
    }

    public static ApplicationResponse toResponse(Application application) {
        return new ApplicationResponse(
                application.getId(),
                application.getOrganizationId(),
                application.getCandidate().getId(),
                application.getCandidate().getFirstName() + " " + application.getCandidate().getLastName(),
                application.getJob().getId(),
                application.getJob().getTitle(),
                application.getStage(),
                application.isActive(),
                application.getStageChangedAt(),
                application.getCreatedByUserId(),
                application.getCreatedAt(),
                application.getUpdatedAt());
    }

    public static ApplicationDetailResponse toDetail(Application application) {
        return new ApplicationDetailResponse(toResponse(application),
                application.getHistory().stream().map(ApplicationMapper::toResponse).toList());
    }

    private static StageChangeResponse toResponse(ApplicationStageChange change) {
        return new StageChangeResponse(change.getFromStage(), change.getToStage(), change.getReason(),
                change.getChangedByUserId(), change.getChangedAt());
    }
}
