package com.talentOS.talentos.audit.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.UuidGenerator;

/**
 * One recorded security-relevant event. Append-only.
 *
 * <p>Design choices:
 * <ul>
 *   <li>{@code @Immutable}: Hibernate never issues an UPDATE for this entity, and there is no update or
 *       delete API. An audit trail that can be edited is not evidence.</li>
 *   <li>Does not extend BaseEntity: no updatedAt or @Version, because a row never changes.</li>
 *   <li>No foreign keys: the trail must outlive the rows it mentions, and some events have no
 *       organization (a failed login for an unknown email).</li>
 *   <li>Not @TenantId-scoped: events are written as root for specific tenants and some have no tenant.
 *       Reads are scoped explicitly by organization instead (AuditService.list).</li>
 *   <li>{@code details} holds short, non-sensitive context only: never passwords, tokens or emails.</li>
 * </ul>
 */
@Entity
@Immutable
@Table(name = "audit_logs",
        // The only read path: "this organization's events, newest first".
        indexes = @Index(name = "idx_audit_logs_org_occurred", columnList = "organization_id, occurred_at"))
public class AuditLog {

    public static final int DETAILS_MAX_LENGTH = 500;

    @Id
    @UuidGenerator(style = UuidGenerator.Style.VERSION_7)
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;

    /** Null only for events that belong to no organization. */
    @Column(name = "organization_id", updatable = false)
    private UUID organizationId;

    /** Who did it; null when nobody was logged in (e.g. a failed login). */
    @Column(name = "actor_user_id", updatable = false)
    private UUID actorUserId;

    @Enumerated(EnumType.STRING)
    @Column(name = "action", nullable = false, length = 50, updatable = false)
    private AuditAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "outcome", nullable = false, length = 10, updatable = false)
    private AuditOutcome outcome;

    @Column(name = "target_type", length = 30, updatable = false)
    private String targetType;

    @Column(name = "target_id", updatable = false)
    private UUID targetId;

    @Column(name = "details", length = DETAILS_MAX_LENGTH, updatable = false)
    private String details;

    protected AuditLog() {
        // for JPA
    }

    public AuditLog(Instant occurredAt, UUID organizationId, UUID actorUserId, AuditAction action,
                    AuditTarget target, String details) {
        this.occurredAt = occurredAt;
        this.organizationId = organizationId;
        this.actorUserId = actorUserId;
        this.action = action;
        this.outcome = action.outcome();
        this.targetType = target == null ? null : target.type();
        this.targetId = target == null ? null : target.id();
        this.details = details == null || details.length() <= DETAILS_MAX_LENGTH
                ? details
                : details.substring(0, DETAILS_MAX_LENGTH);
    }

    public UUID getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }

    public UUID getActorUserId() {
        return actorUserId;
    }

    public AuditAction getAction() {
        return action;
    }

    public AuditOutcome getOutcome() {
        return outcome;
    }

    public String getTargetType() {
        return targetType;
    }

    public UUID getTargetId() {
        return targetId;
    }

    public String getDetails() {
        return details;
    }
}
