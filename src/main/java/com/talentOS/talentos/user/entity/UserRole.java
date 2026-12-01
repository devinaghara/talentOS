package com.talentOS.talentos.user.entity;

import static com.talentOS.talentos.common.security.Permission.AUDIT_LOG_VIEW;
import static com.talentOS.talentos.common.security.Permission.ORGANIZATION_MANAGE;
import static com.talentOS.talentos.common.security.Permission.ORGANIZATION_VIEW;
import static com.talentOS.talentos.common.security.Permission.USER_MANAGE;
import static com.talentOS.talentos.common.security.Permission.USER_VIEW;

import java.util.EnumSet;
import java.util.Set;

import com.talentOS.talentos.common.security.Permission;

/**
 * Roles a member of an organization can have (exactly one per user), and the permissions each grants.
 * THIS is the role → permission matrix for tenant roles; endpoints only ever check permissions.
 *
 * <p>Platform roles such as SUPER_ADMIN are deliberately NOT here (see PlatformRole): they are not
 * tenant members and can never be assigned through the organization's user-management API.
 *
 * <p>RECRUITER, HIRING_MANAGER and INTERVIEWER currently differ only in name: they will diverge as
 * the recruitment modules add JOB_*, CANDIDATE_* and INTERVIEW_* permissions.
 */
public enum UserRole {

    ORG_ADMIN(USER_VIEW, USER_MANAGE, ORGANIZATION_VIEW, ORGANIZATION_MANAGE, AUDIT_LOG_VIEW),
    RECRUITER(USER_VIEW, ORGANIZATION_VIEW),
    HIRING_MANAGER(USER_VIEW, ORGANIZATION_VIEW),
    INTERVIEWER(USER_VIEW, ORGANIZATION_VIEW);

    private final Set<Permission> permissions;

    UserRole(Permission first, Permission... rest) {
        this.permissions = Set.copyOf(EnumSet.of(first, rest)); // immutable: nobody can add a permission at runtime
    }

    public Set<Permission> permissions() {
        return permissions;
    }
}
