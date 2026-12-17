package com.talentOS.talentos.user.entity;

import static com.talentOS.talentos.common.security.Permission.APPLICATION_MANAGE;
import static com.talentOS.talentos.common.security.Permission.APPLICATION_VIEW;
import static com.talentOS.talentos.common.security.Permission.AUDIT_LOG_VIEW;
import static com.talentOS.talentos.common.security.Permission.CANDIDATE_MANAGE;
import static com.talentOS.talentos.common.security.Permission.CANDIDATE_VIEW;
import static com.talentOS.talentos.common.security.Permission.JOB_MANAGE;
import static com.talentOS.talentos.common.security.Permission.JOB_VIEW;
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
 * <p>Jobs: everyone in the hiring team can read them (an interviewer must know what they interview for);
 * recruiters and hiring managers write them (a hiring manager usually owns the requisition, a recruiter publishes it).
 *
 * <p>Candidates are personal data, so least privilege: recruiters own the talent pool, hiring managers review it,
 * interviewers get nothing yet (Interviews will grant access to the candidates they are actually assigned to).
 * Hiring managers move applications through the pipeline (they decide shortlists and offers) but do not edit profiles.
 */
public enum UserRole {

    ORG_ADMIN(USER_VIEW, USER_MANAGE, ORGANIZATION_VIEW, ORGANIZATION_MANAGE, AUDIT_LOG_VIEW, JOB_VIEW, JOB_MANAGE,
            CANDIDATE_VIEW, CANDIDATE_MANAGE, APPLICATION_VIEW, APPLICATION_MANAGE),
    RECRUITER(USER_VIEW, ORGANIZATION_VIEW, JOB_VIEW, JOB_MANAGE, CANDIDATE_VIEW, CANDIDATE_MANAGE,
            APPLICATION_VIEW, APPLICATION_MANAGE),
    HIRING_MANAGER(USER_VIEW, ORGANIZATION_VIEW, JOB_VIEW, JOB_MANAGE, CANDIDATE_VIEW,
            APPLICATION_VIEW, APPLICATION_MANAGE),
    INTERVIEWER(USER_VIEW, ORGANIZATION_VIEW, JOB_VIEW);

    private final Set<Permission> permissions;

    UserRole(Permission first, Permission... rest) {
        this.permissions = Set.copyOf(EnumSet.of(first, rest)); // immutable: nobody can add a permission at runtime
    }

    public Set<Permission> permissions() {
        return permissions;
    }
}
