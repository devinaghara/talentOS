package com.talentOS.talentos.job.mapper;

import com.talentOS.talentos.job.dto.JobRequest;
import com.talentOS.talentos.job.dto.JobResponse;
import com.talentOS.talentos.job.dto.JobTemplateResponse;
import com.talentOS.talentos.job.entity.Job;
import com.talentOS.talentos.job.entity.JobDetails;
import com.talentOS.talentos.job.entity.JobTemplate;

/** Must run inside the service transaction: reading the skills initializes a lazy collection. */
public final class JobMapper {

    private JobMapper() {
    }

    public static JobResponse toResponse(Job job) {
        JobDetails details = job.details();
        return new JobResponse(
                job.getId(),
                job.getOrganizationId(),
                details.title(),
                details.description(),
                details.department(),
                details.location(),
                details.workplaceType(),
                details.employmentType(),
                details.minExperienceYears(),
                details.maxExperienceYears(),
                details.requiredSkills(),
                details.preferredSkills(),
                job.getStatus(),
                job.getPublishedAt(),
                job.getClosedAt(),
                job.getCreatedByUserId(),
                job.getCreatedAt(),
                job.getUpdatedAt());
    }

    public static JobTemplateResponse toResponse(JobTemplate template) {
        return new JobTemplateResponse(
                template.getId(),
                template.getOrganizationId(),
                template.getName(),
                JobRequest.from(template.details()),
                template.getCreatedAt(),
                template.getUpdatedAt());
    }
}
