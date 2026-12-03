package com.talentOS.talentos.support;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import com.talentOS.talentos.common.mail.EmailMessage;
import com.talentOS.talentos.common.mail.EmailSender;

/**
 * Replaces SMTP in tests (@Primary wins over SmtpEmailSender): every email lands in memory, where tests
 * read the link exactly like a user reading their inbox.
 *
 * <p>Static store: Spring may run several test contexts in one JVM, and AuthTestClient is created with
 * {@code new}. Tests use unique addresses, so they never read each other's mail.
 */
@Primary
@Component
public class TestMailbox implements EmailSender {

    private static final Map<String, List<EmailMessage>> INBOXES = new ConcurrentHashMap<>();
    private static final Pattern TOKEN = Pattern.compile("[?&]token=([A-Za-z0-9_-]+)");
    private static final Duration WAIT = Duration.ofSeconds(10);

    public enum Kind {
        VERIFICATION("Verify your email"),
        PASSWORD_RESET("Reset your");

        private final String subjectPrefix;

        Kind(String subjectPrefix) {
            this.subjectPrefix = subjectPrefix;
        }
    }

    @Override
    public void send(EmailMessage message) {
        INBOXES.computeIfAbsent(key(message.to()), k -> new ArrayList<>());
        synchronized (INBOXES) {
            INBOXES.get(key(message.to())).add(message);
        }
    }

    /**
     * Waits (emails are sent asynchronously after commit) for the next email of this kind, removes it from the
     * inbox and returns it. Each email can be taken once, like reading and archiving it.
     */
    public static EmailMessage take(String address, Kind kind) {
        Instant deadline = Instant.now().plus(WAIT);
        while (Instant.now().isBefore(deadline)) {
            synchronized (INBOXES) {
                Iterator<EmailMessage> it = INBOXES.getOrDefault(key(address), List.of()).iterator();
                while (it.hasNext()) {
                    EmailMessage message = it.next();
                    if (message.subject().startsWith(kind.subjectPrefix)) {
                        it.remove();
                        return message;
                    }
                }
            }
            sleep();
        }
        throw new AssertionError("No " + kind + " email arrived for " + address + " within " + WAIT);
    }

    /** The raw token from the link in the next email of this kind. */
    public static String takeToken(String address, Kind kind) {
        return tokenIn(take(address, kind));
    }

    public static String tokenIn(EmailMessage message) {
        Matcher matcher = TOKEN.matcher(message.body());
        if (!matcher.find()) {
            throw new AssertionError("No token link in email: " + message.subject());
        }
        return matcher.group(1);
    }

    /** How many unread emails of this kind are waiting (after giving async delivery a moment). */
    public static long count(String address, Kind kind) {
        pause(500); // "nothing arrived" needs a real grace period for the async sender
        synchronized (INBOXES) {
            return INBOXES.getOrDefault(key(address), List.of()).stream()
                    .filter(m -> m.subject().startsWith(kind.subjectPrefix)).count();
        }
    }

    private static String key(String address) {
        return address.strip().toLowerCase(Locale.ROOT);
    }

    private static void sleep() {
        pause(50);
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(ex);
        }
    }
}
