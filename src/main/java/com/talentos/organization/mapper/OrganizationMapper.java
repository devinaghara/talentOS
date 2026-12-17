package com.talentos.organization.mapper;

import com.talentos.organization.dto.OrganizationResponse;
import com.talentos.organization.entity.Organization;

/** Entity → DTO. The only place that decides which entity fields leave the API. */
public final class OrganizationMapper {

    private OrganizationMapper() {
    }

    public static OrganizationResponse toResponse(Organization organization) {
        return new OrganizationResponse(
                organization.getId(),
                organization.getName(),
                organization.getSlug(),
                organization.getStatus(),
                organization.getCreatedAt(),
                organization.getUpdatedAt());
    }
}
