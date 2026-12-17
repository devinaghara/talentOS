package com.talentOS.talentos.common.security;

/**
 * Everything an endpoint can require. Endpoints check permissions, never roles:
 * which roles hold a permission is decided in one place (the role enums), so changing
 * "who may do X" never touches a controller.
 *
 * <p>Only permissions that are actually enforced exist. INTERVIEW_*,
 * ANALYTICS_VIEW and BILLING_MANAGE are added together with their modules.
 *
 * <p>Naming: RESOURCE_ACTION. VIEW = read; MANAGE = create/update/state changes.
 */
public enum Permission {

    // ---- Tenant permissions: always scoped to the caller's own organization ----------------

    /** List and view members of my organization. */
    USER_VIEW,
    /** Add members, change their name/role, disable/enable them. */
    USER_MANAGE,
    /** View my organization's profile. */
    ORGANIZATION_VIEW,
    /** Rename my organization. */
    ORGANIZATION_MANAGE,
    /** Read my organization's audit log (who did what, failed logins, token-theft signals). */
    AUDIT_LOG_VIEW,
    /** Search and view jobs and job templates. */
    JOB_VIEW,
    /** Create, edit, publish, unpublish, close and delete jobs; manage job templates. */
    JOB_MANAGE,
    /** Search and view candidate profiles and download their resumes (personal data). */
    CANDIDATE_VIEW,
    /** Create, edit and delete candidates; upload and delete resumes. */
    CANDIDATE_MANAGE,
    /** See applications, their pipeline stage and stage history, and per-job pipeline counts. */
    APPLICATION_VIEW,
    /** Create applications and move them through the pipeline (advance, reject, withdraw). */
    APPLICATION_MANAGE,

    // ---- Platform permissions: across all tenants, never held by tenant roles --------------

    /** List, create, rename, suspend, activate and delete any organization. */
    PLATFORM_ORGANIZATION_MANAGE
}
