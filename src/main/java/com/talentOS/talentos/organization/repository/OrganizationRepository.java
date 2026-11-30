package com.talentOS.talentos.organization.repository;

import java.util.Optional;
import java.util.UUID;

import jakarta.persistence.LockModeType;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    /**
     * SELECT ... FOR UPDATE on the organization row. Used as a per-tenant mutex: any transaction that
     * must check-then-change an organization-wide invariant (e.g. "at least one active ORG_ADMIN")
     * takes this lock first, so two such transactions for the same tenant run one after the other.
     * Held until commit/rollback; other tenants are unaffected.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Organization o where o.id = :id")
    Optional<Organization> findByIdForUpdate(@Param("id") UUID id);
}
