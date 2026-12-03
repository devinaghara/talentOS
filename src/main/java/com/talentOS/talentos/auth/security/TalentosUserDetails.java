package com.talentOS.talentos.auth.security;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import com.talentOS.talentos.organization.entity.OrganizationStatus;
import com.talentOS.talentos.user.entity.User;

/**
 * Adapter between our User entity and Spring Security's UserDetails contract, used ONLY during
 * login (email + password check). A snapshot, not the entity, so it is safe outside a transaction.
 */
public final class TalentosUserDetails implements UserDetails {

    private final UUID userId;
    private final UUID organizationId;
    private final String email;
    private final String passwordHash;
    private final String role;
    private final boolean enabled;
    private final boolean emailVerified;

    private TalentosUserDetails(UUID userId, UUID organizationId, String email, String passwordHash,
                                String role, boolean enabled, boolean emailVerified) {
        this.userId = userId;
        this.organizationId = organizationId;
        this.email = email;
        this.passwordHash = passwordHash;
        this.role = role;
        this.enabled = enabled;
        this.emailVerified = emailVerified;
    }

    /** Requires the organization to be loaded (fetch join): it checks the organization's status too. */
    public static TalentosUserDetails from(User user) {
        boolean enabled = user.isActive() && user.getOrganization().getStatus() == OrganizationStatus.ACTIVE;
        return new TalentosUserDetails(user.getId(), user.getOrganizationId(), user.getEmail(),
                user.getPasswordHash(), user.getRole().name(), enabled, user.isEmailVerified());
    }

    /**
     * Deliberately NOT mapped to isEnabled(): Spring checks isEnabled() BEFORE the password, so an
     * "unverified" answer there would tell anyone typing a random password that the account exists.
     * AuthService checks this only AFTER the password was proven correct.
     */
    public boolean emailVerified() {
        return emailVerified;
    }

    public UUID userId() {
        return userId;
    }

    public UUID organizationId() {
        return organizationId;
    }

    public String role() {
        return role;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    /** Disabled user OR suspended/deleted organization → login refused (DisabledException). */
    @Override
    public boolean isEnabled() {
        return enabled;
    }

    @Override
    public String toString() {
        return "TalentosUserDetails[userId=%s, role=%s, enabled=%s]".formatted(userId, role, enabled);
    }
}
