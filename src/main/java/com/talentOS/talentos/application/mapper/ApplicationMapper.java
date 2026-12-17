package com.talentOS.talentos.application.mapper;

import com.talentOS.talentos.application.dto.ApplicationDetailResponse;
import com.talentOS.talentos.application.dto.ApplicationResponse;
import com.talentOS.talentos.application.dto.StageChangeResponse;
import com.talentOS.talentos.application.entity.Application;
import com.talentOS.talentos.application.entity.ApplicationStageChange;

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
