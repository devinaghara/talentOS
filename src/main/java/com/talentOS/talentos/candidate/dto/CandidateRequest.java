package com.talentOS.talentos.candidate.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.candidate.entity.CandidateProfile;
import com.talentOS.talentos.candidate.entity.CandidateSource;
import com.talentOS.talentos.common.text.SkillNames;

/**
 * Body of POST/PUT /api/v1/candidates. PUT replaces the whole profile (lists included).
 * {@code List<@Valid WorkExperienceDto>}: @Valid on the type argument validates every nested item.
 */
public record CandidateRequest(

        @Schema(example = "Riya")
        @NotBlank(message = "First name is required")
        @Size(max = CandidateProfile.NAME_MAX_LENGTH, message = "First name must be at most 100 characters")
        String firstName,

        @Schema(example = "Sharma")
        @NotBlank(message = "Last name is required")
        @Size(max = CandidateProfile.NAME_MAX_LENGTH, message = "Last name must be at most 100 characters")
        String lastName,

        @Schema(example = "riya.sharma@example.com")
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid email address")
        @Size(max = CandidateProfile.EMAIL_MAX_LENGTH, message = "Email must be at most 254 characters")
        String email,

        @Schema(example = "+91 98765 43210")
        @Size(max = CandidateProfile.PHONE_MAX_LENGTH, message = "Phone must be at most 30 characters")
        String phone,

        @Schema(example = "Backend engineer, payments")
        @Size(max = CandidateProfile.HEADLINE_MAX_LENGTH, message = "Headline must be at most 150 characters")
        String headline,

        @Schema(example = "Pune, India")
        @Size(max = CandidateProfile.LOCATION_MAX_LENGTH, message = "Location must be at most 150 characters")
        String location,

        @Size(max = CandidateProfile.SUMMARY_MAX_LENGTH, message = "Summary must be at most 2000 characters")
        String summary,

        @Schema(example = "5")
        @PositiveOrZero(message = "Years of experience cannot be negative")
        @Max(value = CandidateProfile.MAX_YEARS_OF_EXPERIENCE, message = "Years of experience must be at most 60")
        Integer yearsOfExperience,

        @Schema(example = "REFERRAL")
        CandidateSource source,

        @Schema(example = "[\"Java\", \"Spring Boot\", \"PostgreSQL\"]")
        @Size(max = 50, message = "At most 50 skills")
        List<@NotBlank(message = "Skill names cannot be blank")
             @Size(max = SkillNames.MAX_LENGTH, message = "Skill names must be at most 60 characters") String> skills,

        @Size(max = 30, message = "At most 30 experience entries")
        List<@NotNull(message = "Experience entries cannot be null") @Valid WorkExperienceDto> experience,

        @Size(max = 15, message = "At most 15 education entries")
        List<@NotNull(message = "Education entries cannot be null") @Valid EducationDto> education,

        @Size(max = 10, message = "At most 10 links")
        List<@NotNull(message = "Links cannot be null") @Valid LinkDto> links
) {

    public CandidateProfile toProfile() {
        return new CandidateProfile(firstName, lastName, email, phone, headline, location, summary, yearsOfExperience,
                source, skills,
                experience == null ? null : experience.stream().map(WorkExperienceDto::toEmbeddable).toList(),
                education == null ? null : education.stream().map(EducationDto::toEmbeddable).toList(),
                links == null ? null : links.stream().map(LinkDto::toEmbeddable).toList());
    }
}
