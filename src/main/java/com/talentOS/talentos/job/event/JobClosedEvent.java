package com.talentOS.talentos.job.event;

import java.util.UUID;

/**
 * Published (synchronously, inside the closing transaction) when a job becomes CLOSED.
 *
 * <p>The job module does not know applications exist: it announces a fact, and the application module reacts
 * (auto-rejects open applications). Dependencies point one way only: application → job, never job → application.
 * Because listeners run in the same transaction, closing and rejecting commit or roll back together.
 */
public record JobClosedEvent(UUID jobId, UUID organizationId, UUID closedByUserId) {
}
