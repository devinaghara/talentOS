package com.talentOS.talentos.audit.repository;

import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.repository.Repository;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditLog;

/**
 * Extends the bare {@code Repository} marker instead of JpaRepository on purpose: it exposes only
 * save and two scoped reads. No delete, no saveAll-over-existing, no unscoped findAll. The narrowest
 * API that does the job is part of keeping the trail append-only and tenant-safe.
 */
public interface AuditLogRepository extends Repository<AuditLog, UUID> {

    AuditLog save(AuditLog auditLog);

    Page<AuditLog> findAllByOrganizationId(UUID organizationId, Pageable pageable);

    Page<AuditLog> findAllByOrganizationIdAndAction(UUID organizationId, AuditAction action, Pageable pageable);
}
