package com.talentOS.talentos.job.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import com.talentOS.talentos.job.entity.Job;

/**
 * JpaSpecificationExecutor adds {@code findAll(Specification, Pageable)}: the search endpoint composes its
 * WHERE clause at runtime from whichever filters the caller sent (see JobSpecifications).
 */
public interface JobRepository extends JpaRepository<Job, UUID>, JpaSpecificationExecutor<Job> {

    Optional<Job> findByIdAndOrganizationId(UUID id, UUID organizationId);
}
