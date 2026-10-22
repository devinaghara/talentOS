package com.talentOS.talentos.organization.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.common.persistence.BaseEntity;

/**
 * The tenant root: every organization-owned resource (users, jobs, candidates...) will reference it.
 *
 * <p>State changes go through intention-revealing methods ({@link #suspend()}, {@link #activate()}...)
 * that enforce the allowed transitions. There are deliberately no public setters.
 */
@Entity
@Table(
        name = "organizations",
        uniqueConstraints = @UniqueConstraint(name = "uk_organizations_slug", columnNames = "slug"))
public class Organization extends BaseEntity {

    public static final int NAME_MAX_LENGTH = 150;
    public static final int SLUG_MIN_LENGTH = 2;
    public static final int SLUG_MAX_LENGTH = 63;

    @Column(name = "name", nullable = false, length = NAME_MAX_LENGTH)
    private String name;

    /** Immutable after creation: URLs and integrations may depend on it. Stays reserved after soft delete. */
    @Column(name = "slug", nullable = false, length = SLUG_MAX_LENGTH, updatable = false)
    private String slug;

    /** Stored as text ('ACTIVE'), never as ordinal (0), so reordering the enum cannot corrupt data. */
    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private OrganizationStatus status;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    protected Organization() {
        // for JPA
    }

    public Organization(String name, String slug) {
        this.name = name;
        this.slug = slug;
        this.status = OrganizationStatus.ACTIVE;
    }

    public void rename(String newName) {
        this.name = newName;
    }

    public void suspend() {
        if (status != OrganizationStatus.ACTIVE) {
            throw new BusinessRuleException("Only an active organization can be suspended");
        }
        this.status = OrganizationStatus.SUSPENDED;
    }

    public void activate() {
        if (status != OrganizationStatus.SUSPENDED) {
            throw new BusinessRuleException("Only a suspended organization can be activated");
        }
        this.status = OrganizationStatus.ACTIVE;
    }

    public void markDeleted(Instant deletedAt) {
        if (status == OrganizationStatus.DELETED) {
            throw new BusinessRuleException("Organization is already deleted");
        }
        this.status = OrganizationStatus.DELETED;
        this.deletedAt = deletedAt;
    }

    public boolean isDeleted() {
        return status == OrganizationStatus.DELETED;
    }

    public String getName() {
        return name;
    }

    public String getSlug() {
        return slug;
    }

    public OrganizationStatus getStatus() {
        return status;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
