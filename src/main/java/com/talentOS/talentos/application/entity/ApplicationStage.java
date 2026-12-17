package com.talentOS.talentos.application.entity;

import java.util.Optional;

/**
 * The hiring pipeline. Active stages move strictly forward, one step at a time; any active stage can end in
 * REJECTED or WITHDRAWN. Terminal stages never change again.
 *
 * <pre>
 *   APPLIED → SCREENING → SHORTLISTED → INTERVIEW → OFFER → HIRED
 *      └──────────┴────────────┴────────────┴─────────┴──→ REJECTED | WITHDRAWN
 * </pre>
 */
public enum ApplicationStage {

    APPLIED,
    SCREENING,
    SHORTLISTED,
    INTERVIEW,
    OFFER,
    /** Terminal: the candidate accepted the offer. */
    HIRED,
    /** Terminal and final for this job: the candidate cannot apply to it again. */
    REJECTED,
    /** Terminal: the candidate pulled out. They may apply to the same job again later. */
    WITHDRAWN;

    public boolean isTerminal() {
        return this == HIRED || this == REJECTED || this == WITHDRAWN;
    }

    /** The only stage {@code advance} may move to; empty for terminal stages. */
    public Optional<ApplicationStage> next() {
        return switch (this) {
            case APPLIED -> Optional.of(SCREENING);
            case SCREENING -> Optional.of(SHORTLISTED);
            case SHORTLISTED -> Optional.of(INTERVIEW);
            case INTERVIEW -> Optional.of(OFFER);
            case OFFER -> Optional.of(HIRED);
            case HIRED, REJECTED, WITHDRAWN -> Optional.empty();
        };
    }
}
