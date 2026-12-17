package com.talentOS.talentos.application.dto;

import java.util.List;

/** The pipeline row plus its complete history, oldest first. */
public record ApplicationDetailResponse(ApplicationResponse application, List<StageChangeResponse> history) {
}
