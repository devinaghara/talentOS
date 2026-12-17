package com.talentOS.talentos.job.entity;

/**
 * Lifecycle of a job, as a small state machine. The allowed moves are written down in ONE place
 * ({@link #canTransitionTo}); the entity asks this enum before every status change.
 *
 * <pre>
 *   DRAFT ──publish──▶ PUBLISHED ──close──▶ CLOSED (terminal)
 *     ▲                    │
 *     └─────unpublish──────┘
 *
 *   DRAFT ──close──▶ CLOSED      (abandoning a draft)
 * </pre>
 */
public enum JobStatus {

    /** Being written. Invisible to candidates; may be incomplete; may be deleted. */
    DRAFT,
    /** Open for applications. Must be complete (see Job#publish). */
    PUBLISHED,
    /** No longer hiring. Read-only forever: applications and reports keep pointing at it. */
    CLOSED;

    public boolean canTransitionTo(JobStatus target) {
        return switch (this) {
            case DRAFT -> target == PUBLISHED || target == CLOSED;
            case PUBLISHED -> target == DRAFT || target == CLOSED;
            case CLOSED -> false;
        };
    }
}
