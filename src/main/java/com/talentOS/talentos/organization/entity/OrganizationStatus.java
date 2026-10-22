package com.talentOS.talentos.organization.entity;

/**
 * Allowed transitions:
 * <pre>
 *   ACTIVE ⇄ SUSPENDED
 *   ACTIVE / SUSPENDED → DELETED  (terminal, soft delete)
 * </pre>
 */
public enum OrganizationStatus {
    ACTIVE,
    SUSPENDED,
    DELETED
}
