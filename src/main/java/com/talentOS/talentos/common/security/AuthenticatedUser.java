package com.talentOS.talentos.common.security;

import java.util.UUID;

/**
 * Who is calling, extracted from a verified access token. Injected into controllers with
 * {@code @AuthenticationPrincipal AuthenticatedUser currentUser}.
 *
 * <p>{@code organizationId} is the tenant boundary: every tenant-owned query must be scoped by it.
 * It always comes from the token, never from the request, so a client cannot choose another tenant.
 *
 * @param organizationId null only for platform-level roles (e.g. SUPER_ADMIN)
 * @param role           role name without the "ROLE_" prefix, e.g. "ORG_ADMIN"
 */
public record AuthenticatedUser(UUID userId, UUID organizationId, String role) {

    /** Custom JWT claim names. "sub" (userId) is a standard claim. */
    public static final String ORGANIZATION_CLAIM = "org";
    public static final String ROLE_CLAIM = "role";
}
