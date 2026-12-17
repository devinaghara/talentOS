package com.talentOS.talentos.job.dto;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.job.entity.EmploymentType;
import com.talentOS.talentos.job.entity.JobStatus;
import com.talentOS.talentos.job.entity.WorkplaceType;

/**
 * Optional filters for GET /api/v1/jobs, bound from query parameters (?status=PUBLISHED&skill=java).
 * Every filter left out means "any". All given filters must match (AND).
 */
public record JobSearchCriteria(

        @Parameter(description = "Text contained in the title or description (case-insensitive)", example = "backend")
        @Size(max = 100, message = "q must be at most 100 characters")
        String q,

        @Parameter(description = "Lifecycle status")
        JobStatus status,

        @Parameter(description = "Employment type")
        EmploymentType employmentType,

        @Parameter(description = "Workplace type")
        WorkplaceType workplaceType,

        @Parameter(description = "Text contained in the location (case-insensitive)", example = "pune")
        @Size(max = 150, message = "location must be at most 150 characters")
        String location,

        @Parameter(description = "Text contained in the department (case-insensitive)", example = "engineering")
        @Size(max = 100, message = "department must be at most 100 characters")
        String department,

        @Parameter(description = "Exact skill name, required or preferred (case-insensitive)", example = "Java")
        @Size(max = 60, message = "skill must be at most 60 characters")
        String skill
) {
}
