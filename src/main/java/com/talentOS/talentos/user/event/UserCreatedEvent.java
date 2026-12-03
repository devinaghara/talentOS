package com.talentOS.talentos.user.event;

import java.util.UUID;

/**
 * Published (in-process, synchronously, inside the creating transaction) right after a user row is saved,
 * both for self-registration and for members added by an ORG_ADMIN.
 *
 * <p>Today the auth module listens and issues an email-verification link. The user module does not
 * know that, so it never depends on auth (same pattern as {@link UserDisabledEvent}).
 */
public record UserCreatedEvent(UUID userId) {
}
