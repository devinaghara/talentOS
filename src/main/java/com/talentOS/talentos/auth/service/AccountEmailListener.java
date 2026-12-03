package com.talentOS.talentos.auth.service;

import java.time.Duration;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

import com.talentOS.talentos.auth.config.AccountTokenProperties;
import com.talentOS.talentos.auth.event.AccountEmailRequested;
import com.talentOS.talentos.common.mail.EmailDeliveryException;
import com.talentOS.talentos.common.mail.EmailMessage;
import com.talentOS.talentos.common.mail.EmailSender;
import com.talentOS.talentos.common.mail.MailProperties;

/**
 * Turns {@link AccountEmailRequested} into an email.
 *
 * <ul>
 *   <li><b>AFTER_COMMIT</b>: an email is sent only if the token really exists. If registration rolls back
 *       (e.g. slug taken) nobody receives a link that cannot work.</li>
 *   <li><b>@Async</b>: SMTP can take seconds. The HTTP response does not wait for it, and "request a reset for
 *       an existing account" takes the same time as for an unknown one (no account discovery via timing).</li>
 * </ul>
 * Trade-off: if SMTP is down, the email is lost (logged); the user simply asks for a new link. A durable
 * "outbox" that retries arrives with RabbitMQ in Milestone 21.
 */
@Component
public class AccountEmailListener {

    private static final Logger log = LoggerFactory.getLogger(AccountEmailListener.class);

    static final String VERIFY_PATH = "/verify-email";
    static final String RESET_PATH = "/reset-password";

    private final EmailSender emailSender;
    private final MailProperties mailProperties;
    private final AccountTokenProperties tokenProperties;

    public AccountEmailListener(EmailSender emailSender, MailProperties mailProperties,
                                AccountTokenProperties tokenProperties) {
        this.emailSender = emailSender;
        this.mailProperties = mailProperties;
        this.tokenProperties = tokenProperties;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onAccountEmailRequested(AccountEmailRequested event) {
        try {
            emailSender.send(compose(event));
            log.info("Sent {} email to user {}", event.purpose(), event.userId());
        } catch (EmailDeliveryException ex) {
            // Never log the address or the link: user id + reason is enough to investigate.
            log.warn("Could not send {} email to user {}: {}", event.purpose(), event.userId(), ex.getMessage());
        }
    }

    EmailMessage compose(AccountEmailRequested event) {
        return switch (event.purpose()) {
            case EMAIL_VERIFICATION -> new EmailMessage(event.email(), "Verify your email for TalentOS", """
                    Hi %s,

                    Please confirm your email address to activate your TalentOS account:

                    %s

                    This link works once and expires in %s.
                    If you did not create an account, you can ignore this email.
                    """.formatted(event.firstName(), mailProperties.link(VERIFY_PATH, event.rawToken()),
                    describe(tokenProperties.emailVerificationTtl())));
            case PASSWORD_RESET -> new EmailMessage(event.email(), "Reset your TalentOS password", """
                    Hi %s,

                    Someone (hopefully you) asked to reset your TalentOS password. Choose a new one here:

                    %s

                    This link works once and expires in %s. Resetting signs you out on every device.
                    If you did not ask for this, ignore this email: your password stays the same.
                    """.formatted(event.firstName(), mailProperties.link(RESET_PATH, event.rawToken()),
                    describe(tokenProperties.passwordResetTtl())));
        };
    }

    /** PT24H → "24 hours", PT30M → "30 minutes". */
    static String describe(Duration ttl) {
        long minutes = ttl.toMinutes();
        if (minutes % 60 == 0) {
            long hours = minutes / 60;
            return hours == 1 ? "1 hour" : hours + " hours";
        }
        return minutes == 1 ? "1 minute" : minutes + " minutes";
    }
}
