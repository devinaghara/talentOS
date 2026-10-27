package com.talentOS.talentos.user.event;

import java.util.UUID;

/**
 * Published (in-process, synchronously) when a user is disabled. Listeners run inside the same
 * transaction, so "disable user" and "revoke their sessions" commit or roll back together.
 * The user module does not need to know who listens (today: refresh-token revocation in auth).
 */
public record UserDisabledEvent(UUID userId) {
}
