package com.talentOS.talentos.job.entity;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OrderColumn;
import jakarta.persistence.Table;

import org.hibernate.annotations.BatchSize;

import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.common.tenant.TenantScopedEntity;

/**
 * An open position in one organization.
 *
 * <p>A rich entity: status only changes through {@link #publish}, {@link #unpublish} and {@link #close}, which
 * enforce the lifecycle in {@link JobStatus}. There is no {@code setStatus}: invalid moves cannot even be written.
 */
@Entity
@Table(name = "jobs")
public class Job extends TenantScopedEntity {

    @Column(name = "title", nullable = false, length = JobDetails.TITLE_MAX_LENGTH)
    private String title;

    @Column(name = "description", length = JobDetails.DESCRIPTION_MAX_LENGTH)
    private String description;

    @Column(name = "department", length = JobDetails.DEPARTMENT_MAX_LENGTH)
    private String department;

    @Column(name = "location", length = JobDetails.LOCATION_MAX_LENGTH)
    private String location;

    @Enumerated(EnumType.STRING)
    @Column(name = "workplace_type", nullable = false, length = 10)
    private WorkplaceType workplaceType;

    @Enumerated(EnumType.STRING)
    @Column(name = "employment_type", nullable = false, length = 20)
    private EmploymentType employmentType;

    @Column(name = "min_experience_years")
    private Integer minExperienceYears;

    @Column(name = "max_experience_years")
    private Integer maxExperienceYears;

    /**
     * @ElementCollection: a list of values (not entities) in a side table, loaded LAZILY when first touched.
     * @OrderColumn keeps the recruiter's order. @BatchSize: when a page of 20 jobs is mapped to JSON, Hibernate
     * loads the skills of up to 50 jobs in ONE query (where job_id in (...)) instead of one query per job (N+1).
     */
    @ElementCollection
    @CollectionTable(name = "job_skills",
            joinColumns = @JoinColumn(name = "job_id", foreignKey = @ForeignKey(name = "fk_job_skills_job")))
    @OrderColumn(name = "sort_order")
    @BatchSize(size = 50)
    private List<JobSkill> skills = new ArrayList<>();

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private JobStatus status;

    /** When the job was last put live; cleared again by unpublish. */
    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "closed_at")
    private Instant closedAt;

    /** Who created it. An id, not a @ManyToOne: we never need the User entity when working with a job. */
    @Column(name = "created_by_user_id", nullable = false, updatable = false)
    private UUID createdByUserId;

    protected Job() {
        // for JPA
    }

    /** Every job starts as a DRAFT. */
    public Job(UUID organizationId, UUID createdByUserId, JobDetails details) {
        super(organizationId);
        this.createdByUserId = createdByUserId;
        this.status = JobStatus.DRAFT;
        apply(details);
    }

    public void update(JobDetails details) {
        if (status == JobStatus.CLOSED) {
            throw new BusinessRuleException("A closed job cannot be edited");
        }
        apply(details);
    }

    /**
     * Going live has stricter rules than saving a draft: candidates will read it, and AI matching
     * (later milestones) needs a description and must-have skills to work with.
     */
    public void publish(Instant now) {
        requireTransitionTo(JobStatus.PUBLISHED);
        List<String> missing = new ArrayList<>();
        if (description == null) {
            missing.add("a description");
        }
        if (JobDetails.namesWith(skills, SkillRequirement.REQUIRED).isEmpty()) {
            missing.add("at least one required skill");
        }
        if (!missing.isEmpty()) {
            throw new BusinessRuleException("A job needs " + String.join(" and ", missing) + " before it can be published");
        }
        status = JobStatus.PUBLISHED;
        publishedAt = now;
    }

    public void unpublish() {
        requireTransitionTo(JobStatus.DRAFT);
        status = JobStatus.DRAFT;
        publishedAt = null;
    }

    public void close(Instant now) {
        requireTransitionTo(JobStatus.CLOSED);
        status = JobStatus.CLOSED;
        closedAt = now;
    }

    /** Only drafts may disappear. Anything that was ever live is closed instead, so history keeps pointing at it. */
    public void requireDeletable() {
        if (status != JobStatus.DRAFT) {
            throw new BusinessRuleException("Only draft jobs can be deleted; close the job instead");
        }
    }

    public JobDetails details() {
        return JobDetails.from(title, description, department, location, workplaceType, employmentType,
                minExperienceYears, maxExperienceYears, skills);
    }

    private void requireTransitionTo(JobStatus target) {
        if (!status.canTransitionTo(target)) {
            throw new BusinessRuleException("A %s job cannot become %s".formatted(status, target));
        }
    }

    private void apply(JobDetails details) {
        this.title = details.title();
        this.description = details.description();
        this.department = details.department();
        this.location = details.location();
        this.workplaceType = details.workplaceType();
        this.employmentType = details.employmentType();
        this.minExperienceYears = details.minExperienceYears();
        this.maxExperienceYears = details.maxExperienceYears();
        // Mutate the managed collection instead of replacing it: Hibernate tracks THIS list instance.
        this.skills.clear();
        this.skills.addAll(details.skills());
    }

    public String getTitle() {
        return title;
    }

    public JobStatus getStatus() {
        return status;
    }

    public Instant getPublishedAt() {
        return publishedAt;
    }

    public Instant getClosedAt() {
        return closedAt;
    }

    public UUID getCreatedByUserId() {
        return createdByUserId;
    }
}
