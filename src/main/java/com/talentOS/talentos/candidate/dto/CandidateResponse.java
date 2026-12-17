package com.talentOS.talentos.candidate.dto;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import com.talentOS.talentos.candidate.entity.CandidateSource;

public record CandidateResponse(
        UUID id,
        UUID organizationId,
        String firstName,
        String lastName,
        String email,
        String phone,
        String headline,
        String location,
        String summary,
        Integer yearsOfExperience,
        CandidateSource source,
        List<String> skills,
        List<WorkExperienceDto> experience,
        List<EducationDto> education,
        List<LinkDto> links,
        UUID createdByUserId,
        Instant createdAt,
        Instant updatedAt
) {
}
