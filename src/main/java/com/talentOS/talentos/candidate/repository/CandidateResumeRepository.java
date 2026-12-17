package com.talentOS.talentos.candidate.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.talentOS.talentos.candidate.entity.CandidateResume;

/**
 * Resumes are always addressed through their candidate (…/candidates/{c}/resumes/{r}): every lookup includes the
 * candidate id, so a resume id cannot be combined with another candidate's URL, and the organization id
 * keeps tenants apart.
 */
public interface CandidateResumeRepository extends JpaRepository<CandidateResume, UUID> {

    List<CandidateResume> findAllByCandidateIdAndOrganizationIdOrderByCreatedAtDesc(UUID candidateId, UUID organizationId);

    Optional<CandidateResume> findByIdAndCandidateIdAndOrganizationId(UUID id, UUID candidateId, UUID organizationId);
}
