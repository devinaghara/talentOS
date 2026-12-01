package com.talentOS.talentos.common.tenant;

import java.util.UUID;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import com.talentOS.talentos.common.security.AuthenticatedUser;

/**
 * Tells Hibernate which tenant the current Session belongs to. Hibernate then automatically
 *   - adds {@code organization_id = <tenant>} to every query on a TenantScopedEntity, and
 *   - fills/validates {@code organization_id} on insert.
 *
 * <p>Decision table (evaluated when the Session opens, i.e. at transaction start):
 * <pre>
 *   explicit TenantContext.runAsRoot(...)            → ROOT       (sees every tenant)
 *   authenticated member of an organization          → that organization's id
 *   authenticated platform staff (no organization)   → ROOT
 *   anything else (anonymous, background thread)     → NO_TENANT  (matches nothing: fail closed)
 * </pre>
 */
@Component
public class TenantIdentifierResolver implements CurrentTenantIdentifierResolver<UUID> {

    /** Sentinel for cross-tenant access. Never a real organization id (UUID v7 ids are never all zeros). */
    public static final UUID ROOT = new UUID(0L, 0L);
    /** Sentinel for "no tenant": a value no row has, so tenant-scoped queries return nothing. */
    public static final UUID NO_TENANT = new UUID(0L, 1L);

    private final TenantContext tenantContext;

    public TenantIdentifierResolver(TenantContext tenantContext) {
        this.tenantContext = tenantContext;
    }

    @Override
    public UUID resolveCurrentTenantIdentifier() {
        if (tenantContext.isRootScope()) {
            return ROOT;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof AuthenticatedUser user) {
            return user.organizationId() != null ? user.organizationId() : ROOT;
        }
        return NO_TENANT;
    }

    /** ROOT disables the automatic filter and may insert rows for any organization (registration, platform admin). */
    @Override
    public boolean isRoot(UUID tenantId) {
        return ROOT.equals(tenantId);
    }

    /** Spring opens a new Session per transaction, so there is no long-lived Session to re-validate. */
    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }
}
