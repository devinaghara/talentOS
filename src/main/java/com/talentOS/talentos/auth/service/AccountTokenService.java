package com.talentOS.talentos.auth.service;

import java.time.Clock;
import java.time.Instant;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.auth.config.AccountTokenProperties;
import com.talentOS.talentos.auth.entity.AccountToken;
import com.talentOS.talentos.auth.entity.AccountTokenPurpose;
import com.talentOS.talentos.auth.event.AccountEmailRequested;
import com.talentOS.talentos.auth.repository.AccountTokenRepository;
import com.talentOS.talentos.auth.security.OpaqueTokens;
import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.ErrorCode;
import com.talentOS.talentos.user.entity.User;

/**
 * Issues and redeems the single-use secrets behind emailed links.
 *
 * <p>Every method is MANDATORY: it must run inside the caller's transaction, so "create token" commits
 * together with the business change it belongs to (new user, reset request), and "use token" commits
 * together with its effect (email verified, password changed). Never one without the other.
 */
@Service
@EnableConfigurationProperties(AccountTokenProperties.class)
public class AccountTokenService {

    private final AccountTokenRepository repository;
    private final AccountTokenProperties properties;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public AccountTokenService(AccountTokenRepository repository, AccountTokenProperties properties,
                               ApplicationEventPublisher eventPublisher, Clock clock) {
        this.repository = repository;
        this.properties = properties;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    /**
     * Creates a fresh link for {@code user} and schedules the email (sent after commit).
     *
     * @return false if a link of this kind was sent less than the cooldown ago (nothing is sent),
     *         so an attacker cannot use our endpoints to flood someone's inbox.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean issueAndEmail(User user, AccountTokenPurpose purpose) {
        Instant now = Instant.now(clock);
        if (repository.existsByUserIdAndPurposeAndCreatedAtAfter(user.getId(), purpose, now.minus(properties.resendCooldown()))) {
            return false;
        }
        repository.retireUnused(user.getId(), purpose, now); // only the newest link works

        String rawToken = OpaqueTokens.generate();
        repository.save(new AccountToken(user, purpose, OpaqueTokens.sha256(rawToken), now.plus(properties.ttl(purpose))));
        // The raw token leaves the server exactly once: inside the email.
        eventPublisher.publishEvent(new AccountEmailRequested(user.getId(), user.getEmail(), user.getFirstName(),
                purpose, rawToken));
        return true;
    }

    /**
     * Redeems a link: returns its user and marks the token used, in the caller's transaction.
     * Unknown, expired, already used, superseded or wrong-purpose tokens all get the SAME error, so the
     * response never tells an attacker which of these it was.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public User consume(String rawToken, AccountTokenPurpose purpose) {
        Instant now = Instant.now(clock);
        AccountToken token = repository.findByTokenHashForUpdate(OpaqueTokens.sha256(rawToken))
                .filter(candidate -> candidate.isUsable(purpose, now))
                .orElseThrow(AccountTokenService::invalidLink);
        token.markUsed(now);
        return token.getUser();
    }

    /** Retires every outstanding link of a kind, e.g. other reset links once the password was changed. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void retireAll(User user, AccountTokenPurpose purpose) {
        repository.retireUnused(user.getId(), purpose, Instant.now(clock));
    }

    static ApiException invalidLink() {
        return new ApiException(ErrorCode.INVALID_ACCOUNT_TOKEN, ErrorCode.INVALID_ACCOUNT_TOKEN.defaultMessage());
    }
}
