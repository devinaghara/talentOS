package com.talentOS.talentos.auth.dto;

import java.util.UUID;

import com.talentOS.talentos.organization.entity.OrganizationStatus;
import com.talentOS.talentos.user.entity.UserRole;
import com.talentOS.talentos.user.entity.UserStatus;

/** GET /auth/me: who am I, and which organization am I in. Lets the frontend build its UI after login. */
public record CurrentUserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        UserRole role,
        UserStatus status,
        OrganizationSummary organization
) {

    public record OrganizationSummary(UUID id, String name, String slug, OrganizationStatus status) {
    }
}
