package com.talentOS.talentos.candidate.mapper;

import com.talentOS.talentos.candidate.dto.CandidateResponse;
import com.talentOS.talentos.candidate.dto.EducationDto;
import com.talentOS.talentos.candidate.dto.LinkDto;
import com.talentOS.talentos.candidate.dto.ResumeResponse;
import com.talentOS.talentos.candidate.dto.WorkExperienceDto;
import com.talentOS.talentos.candidate.entity.Candidate;
import com.talentOS.talentos.candidate.entity.CandidateProfile;
import com.talentOS.talentos.candidate.entity.CandidateResume;

/** Must run inside the service transaction: it touches lazy collections. */
public final class CandidateMapper {

    private CandidateMapper() {
    }

    public static CandidateResponse toResponse(Candidate candidate) {
        CandidateProfile p = candidate.profile();
        return new CandidateResponse(
                candidate.getId(),
                candidate.getOrganizationId(),
                p.firstName(), p.lastName(), p.email(), p.phone(), p.headline(), p.location(), p.summary(),
                p.yearsOfExperience(), p.source(), p.skills(),
                p.experience().stream().map(WorkExperienceDto::from).toList(),
                p.education().stream().map(EducationDto::from).toList(),
                p.links().stream().map(LinkDto::from).toList(),
                candidate.getCreatedByUserId(),
                candidate.getCreatedAt(),
                candidate.getUpdatedAt());
    }

    /** getCandidate().getId() on a lazy proxy reads the id it already holds: no query. */
    public static ResumeResponse toResponse(CandidateResume resume) {
        return new ResumeResponse(
                resume.getId(),
                resume.getCandidate().getId(),
                resume.getFileName(),
                resume.getFormat(),
                resume.getFormat().contentType(),
                resume.getSizeBytes(),
                resume.getSha256(),
                resume.getUploadedByUserId(),
                resume.getCreatedAt());
    }
}
