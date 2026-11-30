package com.talentOS.talentos.common.security;

import java.util.Optional;
import java.util.Set;

/**
 * Answers "which permissions does this role name grant?" for a role claim in an access token.
 *
 * <p>Dependency inversion: common/security needs the answer, but organization roles are owned by the
 * user module, and common must not depend on feature modules. So common defines this interface and a
 * feature module provides the implementation (see auth.security.DefaultRolePermissionResolver).
 */
public interface RolePermissionResolver {

    /** Empty when the role name is unknown, which must be treated as an invalid token (fail closed). */
    Optional<Set<Permission>> permissionsFor(String roleName);
}
