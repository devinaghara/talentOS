package com.talentos.job.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.talentos.job.entity.EmploymentType;
import com.talentos.job.entity.JobStatus;
import com.talentos.job.entity.WorkplaceType;

public record JobResponse(
        UUID id,
        UUID organizationId,
        String title,
        String description,
        String department,
        String location,
        WorkplaceType workplaceType,
        EmploymentType employmentType,
        Integer minExperienceYears,
        Integer maxExperienceYears,
        List<String> requiredSkills,
        List<String> preferredSkills,
        JobStatus status,
        Instant publishedAt,
        Instant closedAt,
        UUID createdByUserId,
        Instant createdAt,
        Instant updatedAt
) {
}
