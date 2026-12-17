package com.talentOS.talentos.job.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.job.entity.EmploymentType;
import com.talentOS.talentos.job.entity.JobDetails;
import com.talentOS.talentos.job.entity.JobSkill;
import com.talentOS.talentos.job.entity.WorkplaceType;

/**
 * The editable content of a job: the body of POST/PUT /api/v1/jobs, and the "job" part of a template.
 * PUT replaces everything: a field left out is cleared, a skill left out is removed.
 *
 * <p>{@code List<@NotBlank @Size(max=60) String>}: annotations on a type argument validate EVERY element.
 */
public record JobRequest(

        @Schema(example = "Senior Backend Engineer")
        @NotBlank(message = "Title is required")
        @Size(max = JobDetails.TITLE_MAX_LENGTH, message = "Title must be at most 150 characters")
        String title,

        @Schema(description = "Optional for a draft, required to publish", example = "Design and run the services behind our hiring platform.")
        @Size(max = JobDetails.DESCRIPTION_MAX_LENGTH, message = "Description must be at most 10000 characters")
        String description,

        @Schema(example = "Engineering")
        @Size(max = JobDetails.DEPARTMENT_MAX_LENGTH, message = "Department must be at most 100 characters")
        String department,

        @Schema(example = "Pune, India")
        @Size(max = JobDetails.LOCATION_MAX_LENGTH, message = "Location must be at most 150 characters")
        String location,

        @Schema(example = "HYBRID")
        @NotNull(message = "Workplace type is required")
        WorkplaceType workplaceType,

        @Schema(example = "FULL_TIME")
        @NotNull(message = "Employment type is required")
        EmploymentType employmentType,

        @Schema(example = "4")
        @PositiveOrZero(message = "Minimum experience cannot be negative")
        @Max(value = JobDetails.MAX_EXPERIENCE_YEARS, message = "Minimum experience must be at most 50 years")
        Integer minExperienceYears,

        @Schema(example = "8")
        @PositiveOrZero(message = "Maximum experience cannot be negative")
        @Max(value = JobDetails.MAX_EXPERIENCE_YEARS, message = "Maximum experience must be at most 50 years")
        Integer maxExperienceYears,

        @Schema(description = "Must-have skills, most important first. At least one is needed to publish.",
                example = "[\"Java\", \"Spring Boot\", \"PostgreSQL\"]")
        @Size(max = JobDetails.MAX_SKILLS_PER_REQUIREMENT, message = "At most 30 required skills")
        List<@NotBlank(message = "Skill names cannot be blank")
             @Size(max = JobSkill.NAME_MAX_LENGTH, message = "Skill names must be at most 60 characters") String> requiredSkills,

        @Schema(description = "Nice-to-have skills", example = "[\"Kubernetes\"]")
        @Size(max = JobDetails.MAX_SKILLS_PER_REQUIREMENT, message = "At most 30 preferred skills")
        List<@NotBlank(message = "Skill names cannot be blank")
             @Size(max = JobSkill.NAME_MAX_LENGTH, message = "Skill names must be at most 60 characters") String> preferredSkills
) {

    /** Hands over to the domain value, which applies the cross-field rules (422). */
    public JobDetails toDetails() {
        return new JobDetails(title, description, department, location, workplaceType, employmentType,
                minExperienceYears, maxExperienceYears, requiredSkills, preferredSkills);
    }

    public static JobRequest from(JobDetails details) {
        return new JobRequest(details.title(), details.description(), details.department(), details.location(),
                details.workplaceType(), details.employmentType(), details.minExperienceYears(),
                details.maxExperienceYears(), details.requiredSkills(), details.preferredSkills());
    }
}
