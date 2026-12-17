package com.talentOS.talentos.candidate.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.talentOS.talentos.candidate.entity.Candidate;

public interface CandidateRepository extends JpaRepository<Candidate, UUID>, JpaSpecificationExecutor<Candidate> {

    Optional<Candidate> findByIdAndOrganizationId(UUID id, UUID organizationId);

    boolean existsByOrganizationIdAndEmail(UUID organizationId, String email);

    boolean existsByOrganizationIdAndEmailAndIdNot(UUID organizationId, String email, UUID id);
}
