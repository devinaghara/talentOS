package com.talentOS.talentos.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.auth.entity.RefreshToken;
import com.talentOS.talentos.auth.repository.RefreshTokenRepository;
import com.talentOS.talentos.auth.security.OpaqueTokens;
import com.talentOS.talentos.common.security.JwtProperties;
import com.talentOS.talentos.organization.entity.OrganizationStatus;
import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.event.UserDisabledEvent;

/**
 * Opaque, random, revocable refresh tokens with rotation and reuse detection.
 *
 * <p>Why not a JWT? A refresh token must be revocable server-side (logout, disabled user, theft),
 * which needs a database lookup anyway, so a random string is simpler and reveals nothing.
 */
@Service
public class RefreshTokenService {

    private static final Logger log = LoggerFactory.getLogger(RefreshTokenService.class);
    private final RefreshTokenRepository refreshTokenRepository;
    private final JwtProperties properties;
    private final Clock clock;
    private final AuditService auditService;

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository, JwtProperties properties, Clock clock,
                               AuditService auditService) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.properties = properties;
        this.clock = clock;
        this.auditService = auditService;
    }

    /** New login → new family. MANDATORY: must be called inside the caller's transaction. */
    @Transactional(propagation = Propagation.MANDATORY)
    public IssuedRefreshToken issueForNewSession(User user) {
        return issue(user, UUID.randomUUID());
    }

    /**
     * Exchanges a valid refresh token for a new one (rotation).
     *
     * <p>noRollbackFor: when we detect reuse we revoke the whole family AND then throw. A normal
     * @Transactional method would roll back on that exception and undo the revocation, which is
     * exactly the security action we need to keep.
     */
    @Transactional(noRollbackFor = InvalidRefreshTokenException.class)
    public RotatedSession rotate(String rawToken) {
        Instant now = Instant.now(clock);
        RefreshToken current = refreshTokenRepository.findByTokenHashForUpdate(hash(rawToken))
                .orElseThrow(InvalidRefreshTokenException::new);

        if (current.isRevoked()) {
            // A revoked token came back: someone kept a copy (theft or replay). Kill the whole session.
            // Read the owner BEFORE the bulk update: it clears the persistence context, after which
            // the lazy user proxy could no longer be initialized.
            UUID ownerId = current.getUser().getId();
            UUID organizationId = current.getUser().getOrganizationId();
            int revoked = refreshTokenRepository.revokeFamily(current.getFamilyId(), now);
            log.warn("Refresh token reuse detected for user {}; revoked {} token(s) in its family", ownerId, revoked);
            // Same transaction is enough here: noRollbackFor lets this transaction commit despite the 401.
            auditService.recordAs(null, AuditAction.REFRESH_TOKEN_REUSE_DETECTED, organizationId,
                    AuditTarget.user(ownerId), "revokedTokens=" + revoked);
            throw new InvalidRefreshTokenException();
        }
        if (current.isExpired(now)) {
            throw new InvalidRefreshTokenException();
        }

        User user = current.getUser();
        if (!user.isActive() || user.getOrganization().getStatus() != OrganizationStatus.ACTIVE) {
            refreshTokenRepository.revokeFamily(current.getFamilyId(), now);
            throw new InvalidRefreshTokenException();
        }

        current.revoke(now);
        IssuedRefreshToken next = issue(user, current.getFamilyId());
        return new RotatedSession(user.getId(), user.getOrganizationId(), user.getRole().name(), next);
    }

    /** Logout: revoke the whole session (family). Unknown tokens are ignored: logout is idempotent. */
    @Transactional
    public void revokeSession(String rawToken) {
        refreshTokenRepository.findByTokenHash(hash(rawToken))
                .ifPresent(token -> refreshTokenRepository.revokeFamily(token.getFamilyId(), Instant.now(clock)));
    }

    /**
     * In-process event listener: runs synchronously in the publisher's thread and transaction
     * (UserService.disable), so disabling a user and revoking their sessions are atomic.
     */
    @EventListener
    public void onUserDisabled(UserDisabledEvent event) {
        int revoked = refreshTokenRepository.revokeAllForUser(event.userId(), Instant.now(clock));
        log.info("User {} disabled; revoked {} refresh token(s)", event.userId(), revoked);
    }

    /** Password reset: every device is signed out. MANDATORY: atomic with the password change. */
    @Transactional(propagation = Propagation.MANDATORY)
    public int revokeAllSessions(UUID userId) {
        return refreshTokenRepository.revokeAllForUser(userId, Instant.now(clock));
    }

    // ---- helpers --------------------------------------------------------------------------

    private IssuedRefreshToken issue(User user, UUID familyId) {
        String rawToken = OpaqueTokens.generate();
        Instant expiresAt = Instant.now(clock).plus(properties.refreshTokenTtl());

        refreshTokenRepository.save(new RefreshToken(user, hash(rawToken), familyId, expiresAt));
        return new IssuedRefreshToken(rawToken, expiresAt); // raw value leaves the server exactly once
    }

    static String hash(String rawToken) {
        return OpaqueTokens.sha256(rawToken);
    }

    public record IssuedRefreshToken(String value, Instant expiresAt) {

        @Override
        public String toString() {
            return "IssuedRefreshToken[expiresAt=%s, value=***]".formatted(expiresAt);
        }
    }

    /** What the caller needs to mint a new access token after rotation (no entities leak out). */
    public record RotatedSession(UUID userId, UUID organizationId, String role, IssuedRefreshToken refreshToken) {
    }
}
