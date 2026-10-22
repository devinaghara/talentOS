package com.talentOS.talentos.organization.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.talentOS.talentos.organization.entity.Organization;
import com.talentOS.talentos.organization.entity.OrganizationStatus;

/**
 * Spring Data generates the implementation at startup by parsing method names
 * (e.g. findByIdAndStatusNot → WHERE id = ? AND status <> ?).
 */
public interface OrganizationRepository extends JpaRepository<Organization, UUID> {

    Optional<Organization> findByIdAndStatusNot(UUID id, OrganizationStatus excludedStatus);

    Page<Organization> findAllByStatusNot(OrganizationStatus excludedStatus, Pageable pageable);

    Page<Organization> findAllByStatus(OrganizationStatus status, Pageable pageable);

    /** Checks ALL rows, including soft-deleted ones: a deleted organization's slug stays reserved. */
    boolean existsBySlug(String slug);
}
