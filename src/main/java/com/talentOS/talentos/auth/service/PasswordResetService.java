package com.talentOS.talentos.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.auth.entity.AccountTokenPurpose;
import com.talentOS.talentos.user.UserCredentialRules;
import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.repository.UserRepository;

/**
 * "Forgot password": request a link by email, then set a new password with it.
 *
 * <p>The link is the only proof of identity, so it is short-lived (30 min), single-use, and stored hashed.
 */
@Service
public class PasswordResetService {

    private static final Logger log = LoggerFactory.getLogger(PasswordResetService.class);

    private final AccountTokenService accountTokens;
    private final UserRepository userRepository;
    private final RefreshTokenService refreshTokenService;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;
    private final Clock clock;

    public PasswordResetService(AccountTokenService accountTokens, UserRepository userRepository,
                                RefreshTokenService refreshTokenService, PasswordEncoder passwordEncoder,
                                AuditService auditService, Clock clock) {
        this.accountTokens = accountTokens;
        this.userRepository = userRepository;
        this.refreshTokenService = refreshTokenService;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Same answer (202) for every email, existing or not: no account enumeration.
     * Disabled users get nothing (they could not log in anyway). Unverified users DO get a link:
     * clicking it proves the mailbox too, so a successful reset also verifies the email.
     */
    @Transactional
    public void request(String rawEmail) {
        userRepository.findByEmailWithOrganization(UserCredentialRules.normalizeEmail(rawEmail))
                .filter(User::isActive)
                .ifPresent(user -> {
                    if (accountTokens.issueAndEmail(user, AccountTokenPurpose.PASSWORD_RESET)) {
                        // Actor unknown (nobody is logged in): the ORG_ADMIN sees "a reset was requested for X".
                        auditService.recordAs(null, AuditAction.PASSWORD_RESET_REQUESTED, user.getOrganizationId(),
                                AuditTarget.user(user.getId()), null);
                    }
                });
    }

    @Transactional
    public void confirm(String rawToken, String newPassword) {
        UserCredentialRules.requireValidPassword(newPassword); // before the token is spent
        User user = accountTokens.consume(rawToken, AccountTokenPurpose.PASSWORD_RESET);
        if (!user.isActive()) {
            throw AccountTokenService.invalidLink(); // disabled after the link was sent: the link dies with the account
        }
        UUID userId = user.getId();
        UUID organizationId = user.getOrganizationId();

        user.changePasswordHash(passwordEncoder.encode(newPassword));
        user.markEmailVerified(Instant.now(clock));
        accountTokens.retireAll(user, AccountTokenPurpose.PASSWORD_RESET);     // other reset links die
        accountTokens.retireAll(user, AccountTokenPurpose.EMAIL_VERIFICATION); // no longer needed
        // Whoever knew the old password (maybe an attacker) loses every session. Note: this bulk update
        // clears the persistence context, so the ids were read above and the user is not touched after it.
        refreshTokenService.revokeAllSessions(userId);

        log.info("User {} reset their password; all sessions revoked", userId);
        auditService.recordAs(userId, AuditAction.PASSWORD_RESET_COMPLETED, organizationId, AuditTarget.user(userId), null);
    }
}
