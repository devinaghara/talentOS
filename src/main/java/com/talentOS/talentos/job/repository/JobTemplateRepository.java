package com.talentOS.talentos.job.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.talentOS.talentos.job.entity.JobTemplate;

public interface JobTemplateRepository extends JpaRepository<JobTemplate, UUID> {

    Optional<JobTemplate> findByIdAndOrganizationId(UUID id, UUID organizationId);

    Page<JobTemplate> findAllByOrganizationId(UUID organizationId, Pageable pageable);

    boolean existsByOrganizationIdAndNameIgnoreCase(UUID organizationId, String name);

    boolean existsByOrganizationIdAndNameIgnoreCaseAndIdNot(UUID organizationId, String name, UUID id);
}
