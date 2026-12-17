package com.talentOS.talentos.candidate.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PastOrPresent;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.candidate.entity.WorkExperience;

public record WorkExperienceDto(

        @Schema(example = "Backend Engineer")
        @NotBlank(message = "Job title is required")
        @Size(max = 150, message = "Job title must be at most 150 characters")
        String title,

        @Schema(example = "Globex")
        @NotBlank(message = "Company is required")
        @Size(max = 150, message = "Company must be at most 150 characters")
        String company,

        @Schema(example = "2021-04-01")
        @NotNull(message = "Start date is required")
        @PastOrPresent(message = "Start date cannot be in the future")
        LocalDate startDate,

        @Schema(description = "Leave empty for the current position", example = "2024-06-30")
        LocalDate endDate,

        @Size(max = 2000, message = "Description must be at most 2000 characters")
        String description
) {

    public WorkExperience toEmbeddable() {
        return new WorkExperience(title, company, startDate, endDate, description);
    }

    public static WorkExperienceDto from(WorkExperience value) {
        return new WorkExperienceDto(value.title(), value.company(), value.startDate(), value.endDate(), value.description());
    }
}
