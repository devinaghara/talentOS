package com.talentOS.talentos.candidate.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.candidate.entity.Education;

public record EducationDto(

        @Schema(example = "College of Engineering, Pune")
        @NotBlank(message = "Institution is required")
        @Size(max = 150, message = "Institution must be at most 150 characters")
        String institution,

        @Schema(example = "B.Tech")
        @Size(max = 150, message = "Degree must be at most 150 characters")
        String degree,

        @Schema(example = "Computer Science")
        @Size(max = 150, message = "Field of study must be at most 150 characters")
        String fieldOfStudy,

        @Schema(example = "2015")
        @Min(value = 1900, message = "Start year must be 1900 or later")
        @Max(value = 2100, message = "Start year must be 2100 or earlier")
        Integer startYear,

        @Schema(example = "2019")
        @Min(value = 1900, message = "End year must be 1900 or later")
        @Max(value = 2100, message = "End year must be 2100 or earlier")
        Integer endYear
) {

    public Education toEmbeddable() {
        return new Education(institution, degree, fieldOfStudy, startYear, endYear);
    }

    public static EducationDto from(Education value) {
        return new EducationDto(value.institution(), value.degree(), value.fieldOfStudy(), value.startYear(), value.endYear());
    }
}
