package com.talentOS.talentos.common.security;

import java.util.Set;
import java.util.UUID;

/**
 * Who is calling, extracted from a verified access token. Injected into controllers with
 * {@code @AuthenticationPrincipal AuthenticatedUser currentUser}.
 *
 * <p>{@code organizationId} is the tenant boundary: every tenant-owned query must be scoped by it.
 * It always comes from the token, never from the request, so a client cannot choose another tenant.
 *
 * @param organizationId null only for platform roles (e.g. SUPER_ADMIN)
 * @param role           role name, e.g. "ORG_ADMIN"
 * @param permissions    what this role may do, resolved from the role on every request (never stored in the token)
 */
public record AuthenticatedUser(UUID userId, UUID organizationId, String role, Set<Permission> permissions) {

    /** Custom JWT claim names. "sub" (userId) is a standard claim. */
    public static final String ORGANIZATION_CLAIM = "org";
    public static final String ROLE_CLAIM = "role";

    public AuthenticatedUser {
        permissions = Set.copyOf(permissions); // defensive, immutable copy
    }

    public boolean hasPermission(Permission permission) {
        return permissions.contains(permission);
    }
}
