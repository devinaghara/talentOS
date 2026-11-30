package com.talentOS.talentos.common.security;

import java.util.EnumSet;
import java.util.Set;

/**
 * Roles of TalentOS staff, who operate the platform itself and belong to no organization.
 * Kept separate from organization roles (UserRole) on purpose: a platform role can never be
 * assigned through an organization's user-management API, because that enum has no such constant.
 *
 * <p>Platform roles hold ONLY platform permissions. A SUPER_ADMIN token has no organization,
 * so giving it tenant permissions (USER_VIEW...) would make tenant endpoints run without a tenant.
 */
public enum PlatformRole {

    SUPER_ADMIN(Permission.PLATFORM_ORGANIZATION_MANAGE);

    private final Set<Permission> permissions;

    PlatformRole(Permission first, Permission... rest) {
        this.permissions = Set.copyOf(EnumSet.of(first, rest));
    }

    public Set<Permission> permissions() {
        return permissions;
    }
}
