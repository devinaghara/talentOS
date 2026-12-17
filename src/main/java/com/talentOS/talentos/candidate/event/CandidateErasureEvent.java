package com.talentOS.talentos.candidate.event;

import java.util.UUID;

/**
 * Published inside the delete transaction BEFORE the candidate row is removed, so modules holding data about the
 * candidate (applications) can erase theirs first. A listener failure rolls the whole erasure back: all or nothing.
 */
public record CandidateErasureEvent(UUID candidateId, UUID organizationId) {
}
