package com.talentOS.talentos.auth.security;

import static com.talentOS.talentos.common.security.Permission.APPLICATION_MANAGE;
import static com.talentOS.talentos.common.security.Permission.APPLICATION_VIEW;
import static com.talentOS.talentos.common.security.Permission.AUDIT_LOG_VIEW;
import static com.talentOS.talentos.common.security.Permission.CANDIDATE_MANAGE;
import static com.talentOS.talentos.common.security.Permission.CANDIDATE_VIEW;
import static com.talentOS.talentos.common.security.Permission.JOB_MANAGE;
import static com.talentOS.talentos.common.security.Permission.JOB_VIEW;
import static com.talentOS.talentos.common.security.Permission.ORGANIZATION_MANAGE;
import static com.talentOS.talentos.common.security.Permission.ORGANIZATION_VIEW;
import static com.talentOS.talentos.common.security.Permission.PLATFORM_ORGANIZATION_MANAGE;
import static com.talentOS.talentos.common.security.Permission.USER_MANAGE;
import static com.talentOS.talentos.common.security.Permission.USER_VIEW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;

import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.PlatformRole;
import com.talentOS.talentos.user.entity.UserRole;

/**
 * Pins the complete role → permission matrix. Any change to "who may do what" must update this
 * test too, so it always shows up as an explicit, reviewable diff in a pull request.
 */
class RolePermissionMatrixTest {

    private final DefaultRolePermissionResolver resolver = new DefaultRolePermissionResolver();

    @Test
    void matrixIsExactlyAsDesigned() {
        assertThat(resolver.matrix()).isEqualTo(Map.of(
                "ORG_ADMIN", Set.of(USER_VIEW, USER_MANAGE, ORGANIZATION_VIEW, ORGANIZATION_MANAGE, AUDIT_LOG_VIEW,
                        JOB_VIEW, JOB_MANAGE, CANDIDATE_VIEW, CANDIDATE_MANAGE, APPLICATION_VIEW, APPLICATION_MANAGE),
                "RECRUITER", Set.of(USER_VIEW, ORGANIZATION_VIEW, JOB_VIEW, JOB_MANAGE, CANDIDATE_VIEW, CANDIDATE_MANAGE,
                        APPLICATION_VIEW, APPLICATION_MANAGE),
                "HIRING_MANAGER", Set.of(USER_VIEW, ORGANIZATION_VIEW, JOB_VIEW, JOB_MANAGE, CANDIDATE_VIEW,
                        APPLICATION_VIEW, APPLICATION_MANAGE),
                "INTERVIEWER", Set.of(USER_VIEW, ORGANIZATION_VIEW, JOB_VIEW),
                "SUPER_ADMIN", Set.of(PLATFORM_ORGANIZATION_MANAGE)));
    }

    @Test
    void tenantRolesNeverHoldPlatformPermissions() {
        for (UserRole role : UserRole.values()) {
            assertThat(role.permissions()).as(role.name()).doesNotContain(PLATFORM_ORGANIZATION_MANAGE);
        }
    }

    @Test
    void platformRolesNeverHoldTenantPermissions() {
        // A SUPER_ADMIN token has no organization: tenant permissions would run tenant code without a tenant.
        for (PlatformRole role : PlatformRole.values()) {
            assertThat(role.permissions()).as(role.name()).containsOnly(PLATFORM_ORGANIZATION_MANAGE);
        }
    }

    @Test
    void everyPermissionIsGrantedToAtLeastOneRole() {
        // A permission nobody holds means an endpoint nobody can call: almost certainly a mistake.
        Set<Permission> granted = resolver.matrix().values().stream()
                .flatMap(Set::stream)
                .collect(Collectors.toSet());
        assertThat(granted).containsExactlyInAnyOrder(Permission.values());
    }

    @Test
    void unknownRoleResolvesToNothing() {
        assertThat(resolver.permissionsFor("CEO")).isEmpty();
        assertThat(resolver.permissionsFor("org_admin")).as("case-sensitive").isEmpty();
    }

    @Test
    void permissionSetsAreImmutable() {
        Set<Permission> permissions = UserRole.RECRUITER.permissions();
        assertThatThrownBy(() -> permissions.add(USER_MANAGE))
                .isInstanceOf(UnsupportedOperationException.class);
    }
}
