package com.talentOS.talentos.user.entity;

/**
 * Roles a member of an organization can have (exactly one per user).
 * Platform roles such as SUPER_ADMIN are deliberately NOT here: they are not tenant members
 * and can never be assigned through the organization's user-management API.
 */
public enum UserRole {
    ORG_ADMIN,
    RECRUITER,
    HIRING_MANAGER,
    INTERVIEWER
}
