package com.talentOS.talentos.auth.dto;

import java.util.List;
import java.util.UUID;

import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.organization.entity.OrganizationStatus;
import com.talentOS.talentos.user.entity.UserRole;
import com.talentOS.talentos.user.entity.UserStatus;

/**
 * GET /auth/me: who am I, which organization am I in, and what may I do.
 *
 * <p>{@code permissions} lets the frontend hide buttons the user cannot use. That is UX only:
 * the backend checks every request again and is the only authority.
 */
public record CurrentUserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        UserRole role,
        UserStatus status,
        List<Permission> permissions,
        OrganizationSummary organization
) {

    public record OrganizationSummary(UUID id, String name, String slug, OrganizationStatus status) {
    }
}
