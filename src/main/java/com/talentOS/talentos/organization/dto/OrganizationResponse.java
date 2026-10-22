package com.talentOS.talentos.organization.dto;

import java.time.Instant;
import java.util.UUID;

import com.talentOS.talentos.organization.entity.OrganizationStatus;

public record OrganizationResponse(
        UUID id,
        String name,
        String slug,
        OrganizationStatus status,
        Instant createdAt,
        Instant updatedAt
) {
}
        