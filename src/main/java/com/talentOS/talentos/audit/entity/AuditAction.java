package com.talentOS.talentos.audit.entity;

/**
 * Every security-relevant thing TalentOS records. Each action has a fixed outcome, so a caller
 * cannot accidentally log a failed login as a success.
 */
public enum AuditAction {

    // ---- authentication -------------------------------------------------------------------
    ORGANIZATION_REGISTERED(AuditOutcome.SUCCESS),
    LOGIN_SUCCEEDED(AuditOutcome.SUCCESS),
    LOGIN_FAILED(AuditOutcome.FAILURE),
    REFRESH_TOKEN_REUSE_DETECTED(AuditOutcome.FAILURE),
    EMAIL_VERIFIED(AuditOutcome.SUCCESS),
    PASSWORD_RESET_REQUESTED(AuditOutcome.SUCCESS),
    PASSWORD_RESET_COMPLETED(AuditOutcome.SUCCESS),

    // ---- member management ----------------------------------------------------------------
    USER_CREATED(AuditOutcome.SUCCESS),
    USER_UPDATED(AuditOutcome.SUCCESS),
    USER_DISABLED(AuditOutcome.SUCCESS),
    USER_ENABLED(AuditOutcome.SUCCESS),

    // ---- organization lifecycle -----------------------------------------------------------
    ORGANIZATION_CREATED(AuditOutcome.SUCCESS),
    ORGANIZATION_RENAMED(AuditOutcome.SUCCESS),
    ORGANIZATION_SUSPENDED(AuditOutcome.SUCCESS),
    ORGANIZATION_ACTIVATED(AuditOutcome.SUCCESS),
    ORGANIZATION_DELETED(AuditOutcome.SUCCESS),

    // ---- personal data (candidates) -------------------------------------------------------
    /** A candidate and all their resumes were erased. */
    CANDIDATE_DELETED(AuditOutcome.SUCCESS),
    /** Someone opened a candidate's resume: who looked at whose CV, and when. */
    RESUME_DOWNLOADED(AuditOutcome.SUCCESS);

    private final AuditOutcome outcome;

    AuditAction(AuditOutcome outcome) {
        this.outcome = outcome;
    }

    public AuditOutcome outcome() {
        return outcome;
    }
}
