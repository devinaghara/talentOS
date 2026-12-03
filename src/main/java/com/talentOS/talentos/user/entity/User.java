package com.talentOS.talentos.user.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.common.tenant.TenantScopedEntity;
import com.talentOS.talentos.organization.entity.Organization;

/**
 * A member of exactly one organization. Table is "users" because "user" is a reserved word in PostgreSQL.
 *
 * <p>Tenant-owned: extends TenantScopedEntity, so Hibernate automatically restricts every query to
 * the caller's organization (see TenantIdentifierResolver).
 */
@Entity
@Table(
        name = "users",
        uniqueConstraints = @UniqueConstraint(name = "uk_users_email", columnNames = "email"),
        // PostgreSQL does NOT index foreign keys automatically; "list users of org X" needs this.
        indexes = @Index(name = "idx_users_organization_id", columnList = "organization_id"))
public class User extends TenantScopedEntity {

    public static final int EMAIL_MAX_LENGTH = 254;
    public static final int NAME_MAX_LENGTH = 100;

    /**
     * Many users → one organization, READ-ONLY view of the organization_id column.
     * The column itself is written through the @TenantId field in TenantScopedEntity (one column,
     * two mappings: Hibernate allows only one of them to be insertable/updatable).
     * LAZY: loading a user does not load its organization until it is actually accessed.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, insertable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_users_organization"))
    private Organization organization;

    /** Always stored lower-cased, so uniqueness is effectively case-insensitive. */
    @Column(name = "email", nullable = false, length = EMAIL_MAX_LENGTH)
    private String email;

    /** BCrypt hash with algorithm prefix. Never exposed through any DTO, never logged. */
    @Column(name = "password_hash", nullable = false, length = 100)
    private String passwordHash;

    @Column(name = "first_name", nullable = false, length = NAME_MAX_LENGTH)
    private String firstName;

    @Column(name = "last_name", nullable = false, length = NAME_MAX_LENGTH)
    private String lastName;

    @Enumerated(EnumType.STRING)
    @Column(name = "role", nullable = false, length = 30)
    private UserRole role;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private UserStatus status;

    /**
     * When the user proved they own {@link #email} (clicked a verification or password-reset link).
     * null = not verified: login is refused. A timestamp instead of a boolean keeps the "when" for audits/support.
     */
    @Column(name = "email_verified_at")
    private Instant emailVerifiedAt;

    protected User() {
        // for JPA
    }

    public User(Organization organization, String email, String firstName, String lastName,
                UserRole role, String passwordHash) {
        super(organization.getId());   // the tenant: written to organization_id
        this.organization = organization; // in-memory view for this persistence context
        this.email = email;
        this.firstName = firstName;
        this.lastName = lastName;
        this.role = role;
        this.passwordHash = passwordHash;
        this.status = UserStatus.ACTIVE;
    }

    public void rename(String firstName, String lastName) {
        this.firstName = firstName;
        this.lastName = lastName;
    }

    public void changeRole(UserRole newRole) {
        this.role = newRole;
    }

    public void disable() {
        if (status == UserStatus.DISABLED) {
            throw new BusinessRuleException("User is already disabled");
        }
        this.status = UserStatus.DISABLED;
    }

    public void enable() {
        if (status == UserStatus.ACTIVE) {
            throw new BusinessRuleException("User is already active");
        }
        this.status = UserStatus.ACTIVE;
    }

    /** Idempotent: the first verification time is kept. */
    public void markEmailVerified(Instant now) {
        if (emailVerifiedAt == null) {
            emailVerifiedAt = now;
        }
    }

    public boolean isEmailVerified() {
        return emailVerifiedAt != null;
    }

    /** Takes an already-encoded hash: the entity never sees a raw password. */
    public void changePasswordHash(String newPasswordHash) {
        this.passwordHash = newPasswordHash;
    }

    public Instant getEmailVerifiedAt() {
        return emailVerifiedAt;
    }

    public boolean isActive() {
        return status == UserStatus.ACTIVE;
    }

    public boolean isActiveOrgAdmin() {
        return isActive() && role == UserRole.ORG_ADMIN;
    }

    public Organization getOrganization() {
        return organization;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public UserRole getRole() {
        return role;
    }

    public UserStatus getStatus() {
        return status;
    }
}
