package com.talentOS.talentos.application.entity;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.talentOS.talentos.common.tenant.TenantScopedEntity;

/**
 * One move in an application's history. Immutable (no setters) and only ever created by {@link Application}:
 * there is no way to change a stage without leaving a row here.
 */
@Entity
@Table(name = "application_stage_changes")
public class ApplicationStageChange extends TenantScopedEntity {

    public static final int REASON_MAX_LENGTH = 500;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "application_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_application_stage_changes_application"))
    private Application application;

    /** null only for the first row (the application was created in APPLIED). */
    @Enumerated(EnumType.STRING)
    @Column(name = "from_stage", length = 20, updatable = false)
    private ApplicationStage fromStage;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_stage", nullable = false, length = 20, updatable = false)
    private ApplicationStage toStage;

    @Column(name = "reason", length = REASON_MAX_LENGTH, updatable = false)
    private String reason;

    @Column(name = "changed_by_user_id", nullable = false, updatable = false)
    private UUID changedByUserId;

    @Column(name = "changed_at", nullable = false, updatable = false)
    private Instant changedAt;

    protected ApplicationStageChange() {
        // for JPA
    }

    ApplicationStageChange(Application application, ApplicationStage fromStage, ApplicationStage toStage,
                           String reason, UUID changedByUserId, Instant changedAt) {
        super(application.getOrganizationId());
        this.application = application;
        this.fromStage = fromStage;
        this.toStage = toStage;
        this.reason = reason;
        this.changedByUserId = changedByUserId;
        this.changedAt = changedAt;
    }

    public ApplicationStage getFromStage() {
        return fromStage;
    }

    public ApplicationStage getToStage() {
        return toStage;
    }

    public String getReason() {
        return reason;
    }

    public UUID getChangedByUserId() {
        return changedByUserId;
    }

    public Instant getChangedAt() {
        return changedAt;
    }
}
