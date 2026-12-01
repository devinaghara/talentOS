package com.talentOS.talentos.common.tenant;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;

import org.hibernate.annotations.TenantId;

import com.talentOS.talentos.common.persistence.BaseEntity;

/**
 * Base class for every entity owned by an organization (users now; jobs, candidates, applications next).
 *
 * <p>{@code @TenantId} turns on Hibernate's discriminator-based multi-tenancy for the entity:
 * every query gets {@code organization_id = <current tenant>} added automatically, and an insert
 * whose organization differs from the current tenant is rejected (unless running as root).
 * Extending this class is all a new tenant-owned entity needs to be isolated.
 */
@MappedSuperclass
public abstract class TenantScopedEntity extends BaseEntity {

    @TenantId
    @Column(name = "organization_id", nullable = false, updatable = false)
    private UUID organizationId;

    protected TenantScopedEntity() {
        // for JPA
    }

    protected TenantScopedEntity(UUID organizationId) {
        this.organizationId = organizationId;
    }

    public UUID getOrganizationId() {
        return organizationId;
    }
}
