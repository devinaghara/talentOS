package com.talentOS.talentos.auth.service;

import java.time.Clock;
import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.auth.entity.AccountTokenPurpose;
import com.talentOS.talentos.user.UserCredentialRules;
import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.event.UserCreatedEvent;
import com.talentOS.talentos.user.repository.UserRepository;

/**
 * Proves that a user controls their email address. Until they do, login is refused (AuthService).
 * Applies to everyone: the self-registered owner AND members created by an ORG_ADMIN, because a typo
 * in an address the admin typed must not create a working account for whoever owns that mailbox.
 */
@Service
public class EmailVerificationService {

    private static final Logger log = LoggerFactory.getLogger(EmailVerificationService.class);

    private final AccountTokenService accountTokens;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final Clock clock;

    public EmailVerificationService(AccountTokenService accountTokens, UserRepository userRepository,
                                    AuditService auditService, Clock clock) {
        this.accountTokens = accountTokens;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    /**
     * Synchronous listener: runs inside the transaction that created the user, so user + token commit
     * together. The user was just saved, so getReferenceById returns that same managed instance (no SELECT).
     */
    @EventListener
    public void onUserCreated(UserCreatedEvent event) {
        accountTokens.issueAndEmail(userRepository.getReferenceById(event.userId()), AccountTokenPurpose.EMAIL_VERIFICATION);
    }

    @Transactional
    public void verify(String rawToken) {
        User user = accountTokens.consume(rawToken, AccountTokenPurpose.EMAIL_VERIFICATION);
        user.markEmailVerified(Instant.now(clock));
        log.info("User {} verified their email", user.getId());
        auditService.recordAs(user.getId(), AuditAction.EMAIL_VERIFIED, user.getOrganizationId(),
                AuditTarget.user(user.getId()), null);
    }

    /**
     * Always "accepted" for the caller, whatever happens here: unknown email, already verified, disabled
     * or in cooldown all look identical from outside, so this endpoint cannot be used to discover accounts.
     */
    @Transactional
    public void resend(String rawEmail) {
        userRepository.findByEmailWithOrganization(UserCredentialRules.normalizeEmail(rawEmail))
                .filter(user -> user.isActive() && !user.isEmailVerified())
                .ifPresent(user -> accountTokens.issueAndEmail(user, AccountTokenPurpose.EMAIL_VERIFICATION));
    }
}
