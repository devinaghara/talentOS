package com.talentOS.talentos.auth.event;

import java.util.UUID;

import com.talentOS.talentos.auth.entity.AccountTokenPurpose;

/**
 * "Send this user a link", published inside the transaction that created the token.
 * Delivered by AccountEmailListener only AFTER that transaction commits.
 *
 * <p>Carries everything the email needs, so the (async) listener never touches the database: it runs on a
 * thread without a request, user or tenant. The raw token exists only in memory, never in logs (toString).
 */
public record AccountEmailRequested(UUID userId, String email, String firstName, AccountTokenPurpose purpose,
                                    String rawToken) {

    @Override
    public String toString() {
        return "AccountEmailRequested[userId=%s, purpose=%s, email=***, rawToken=***]".formatted(userId, purpose);
    }
}
