package com.talentOS.talentos.candidate.dto;

import io.swagger.v3.oas.annotations.Parameter;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.candidate.entity.CandidateSource;

/** Optional filters for GET /api/v1/candidates, combined with AND. */
public record CandidateSearchCriteria(

        @Parameter(description = "Text in the full name, email or headline (case-insensitive)", example = "riya")
        @Size(max = 100, message = "q must be at most 100 characters")
        String q,

        @Parameter(description = "Exact skill name (case-insensitive)", example = "Java")
        @Size(max = 60, message = "skill must be at most 60 characters")
        String skill,

        @Parameter(description = "Text in the location (case-insensitive)", example = "pune")
        @Size(max = 150, message = "location must be at most 150 characters")
        String location,

        @Parameter(description = "Where the candidate came from")
        CandidateSource source,

        @Parameter(description = "At least this many years of experience", example = "3")
        @PositiveOrZero(message = "minYearsOfExperience cannot be negative")
        @Max(value = 60, message = "minYearsOfExperience must be at most 60")
        Integer minYearsOfExperience
) {
}
