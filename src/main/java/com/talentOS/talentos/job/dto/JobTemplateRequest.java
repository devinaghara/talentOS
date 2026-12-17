package com.talentOS.talentos.job.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.job.entity.JobTemplate;

/**
 * A template is a name plus exactly the content of a job. Nesting the JobRequest (instead of copying its ten
 * fields) reuses all its validation: {@code @Valid} cascades into the nested object.
 */
public record JobTemplateRequest(

        @Schema(example = "Backend engineer (senior)")
        @NotBlank(message = "Name is required")
        @Size(max = JobTemplate.NAME_MAX_LENGTH, message = "Name must be at most 100 characters")
        String name,

        @NotNull(message = "Job content is required")
        @Valid
        JobRequest job
) {
}
