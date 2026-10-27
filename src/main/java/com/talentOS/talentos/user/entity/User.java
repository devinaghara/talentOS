package com.talentOS.talentos.user.entity;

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
import com.talentOS.talentos.common.persistence.BaseEntity;
import com.talentOS.talentos.organization.entity.Organization;

/**
 * A member of exactly one organization. Table is "users" because "user" is a reserved word in PostgreSQL.
 */
@Entity
@Table(
        name = "users",
        uniqueConstraints = @UniqueConstraint(name = "uk_users_email", columnNames = "email"),
        // PostgreSQL does NOT index foreign keys automatically; "list users of org X" needs this.
        indexes = @Index(name = "idx_users_organization_id", columnList = "organization_id"))
public class User extends BaseEntity {

    public static final int EMAIL_MAX_LENGTH = 254;
    public static final int NAME_MAX_LENGTH = 100;

    /**
     * Many users → one organization. LAZY: loading a user does not load its organization
     * until it is actually accessed. updatable = false: a user can never move to another tenant.
     */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "organization_id", nullable = false, updatable = false,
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

    protected User() {
        // for JPA
    }

    public User(Organization organization, String email, String firstName, String lastName,
                UserRole role, String passwordHash) {
        this.organization = organization;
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
