package com.talentOS.talentos.application.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;

import com.talentOS.talentos.candidate.entity.Candidate;
import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.common.tenant.TenantScopedEntity;
import com.talentOS.talentos.job.entity.Job;

/**
 * A candidate in one job's pipeline: an AGGREGATE ROOT. It owns its history ({@link ApplicationStageChange}):
 * history rows are created only by this class and saved through it (cascade), so "the stage changed" and
 * "the change was recorded" can never get out of sync.
 *
 * <p>The @Version inherited from BaseEntity protects every move: two recruiters advancing the same application
 * at the same moment cannot both succeed; the second gets 409 and must reload.
 */
@Entity
@Table(name = "applications")
public class Application extends TenantScopedEntity {

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidate_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_applications_candidate"))
    private Candidate candidate;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "job_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_applications_job"))
    private Job job;

    @Enumerated(EnumType.STRING)
    @Column(name = "stage", nullable = false, length = 20)
    private ApplicationStage stage;

    @Column(name = "stage_changed_at", nullable = false)
    private Instant stageChangedAt;

    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    /**
     * cascade ALL + orphanRemoval: history rows are saved and deleted together with their application.
     * LAZY (the @OneToMany default): lists of applications never load histories; only the detail view does.
     */
    @OneToMany(mappedBy = "application", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("changedAt ASC")
    private List<ApplicationStageChange> history = new ArrayList<>();

    protected Application() {
        // for JPA
    }

    public Application(Candidate candidate, Job job, UUID createdByUserId, String note, Instant now) {
        super(job.getOrganizationId());
        this.candidate = candidate;
        this.job = job;
        this.createdByUserId = createdByUserId;
        this.stage = ApplicationStage.APPLIED;
        this.stageChangedAt = now;
        history.add(new ApplicationStageChange(this, null, ApplicationStage.APPLIED, note, createdByUserId, now));
    }

    /**
     * Moves to the next stage. The caller states which stage it EXPECTS to reach: if two people click "advance"
     * on a SCREENING application at the same time, both send SHORTLISTED; the first wins, the second's request
     * no longer matches (next is now INTERVIEW) and is refused instead of silently skipping a stage.
     */
    public void advanceTo(ApplicationStage target, UUID actorUserId, String note, Instant now) {
        requireActive();
        ApplicationStage next = stage.next().orElseThrow();
        if (target != next) {
            throw new BusinessRuleException("This application is in %s; it can only advance to %s"
                    .formatted(stage, next));
        }
        moveTo(next, actorUserId, note, now);
    }

    public void reject(UUID actorUserId, String reason, Instant now) {
        requireActive();
        moveTo(ApplicationStage.REJECTED, actorUserId, reason, now);
    }

    public void withdraw(UUID actorUserId, String reason, Instant now) {
        requireActive();
        moveTo(ApplicationStage.WITHDRAWN, actorUserId, reason, now);
    }

    public boolean isActive() {
        return !stage.isTerminal();
    }

    private void requireActive() {
        if (stage.isTerminal()) {
            throw new BusinessRuleException("This application is %s; it can no longer change".formatted(stage));
        }
    }

    private void moveTo(ApplicationStage target, UUID actorUserId, String reason, Instant now) {
        history.add(new ApplicationStageChange(this, stage, target, reason, actorUserId, now));
        stage = target;
        stageChangedAt = now;
    }

    public Candidate getCandidate() {
        return candidate;
    }

    public Job getJob() {
        return job;
    }

    public ApplicationStage getStage() {
        return stage;
    }

    public Instant getStageChangedAt() {
        return stageChangedAt;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }

    public List<ApplicationStageChange> getHistory() {
        return List.copyOf(history);
    }
}
