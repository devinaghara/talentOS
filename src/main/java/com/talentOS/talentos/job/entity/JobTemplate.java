package com.talentOS.talentos.job.entity;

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

import com.talentOS.talentos.common.tenant.TenantScopedEntity;

/**
 * A reusable starting point for jobs the organization hires for again and again. Creating a job from a template
 * COPIES the values: editing the template later never changes jobs that were already created from it.
 *
 * <p>Name uniqueness (per organization, ignoring case) is enforced by the uk_job_templates_org_name index.
 */
@Entity
@Table(name = "job_templates")
public class JobTemplate extends TenantScopedEntity {

    public static final int NAME_MAX_LENGTH = 100;

    @Column(name = "name", nullable = false, length = NAME_MAX_LENGTH)
    private String name;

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

    @ElementCollection
    @CollectionTable(name = "job_template_skills",
            joinColumns = @JoinColumn(name = "job_template_id",
                    foreignKey = @ForeignKey(name = "fk_job_template_skills_template")))
    @OrderColumn(name = "sort_order")
    @BatchSize(size = 50)
    private List<JobSkill> skills = new ArrayList<>();

    protected JobTemplate() {
        // for JPA
    }

    public JobTemplate(UUID organizationId, String name, JobDetails details) {
        super(organizationId);
        update(name, details);
    }

    public void update(String name, JobDetails details) {
        this.name = name.strip();
        this.title = details.title();
        this.description = details.description();
        this.department = details.department();
        this.location = details.location();
        this.workplaceType = details.workplaceType();
        this.employmentType = details.employmentType();
        this.minExperienceYears = details.minExperienceYears();
        this.maxExperienceYears = details.maxExperienceYears();
        this.skills.clear();
        this.skills.addAll(details.skills());
    }

    public JobDetails details() {
        return JobDetails.from(title, description, department, location, workplaceType, employmentType,
                minExperienceYears, maxExperienceYears, skills);
    }

    public String getName() {
        return name;
    }
}
