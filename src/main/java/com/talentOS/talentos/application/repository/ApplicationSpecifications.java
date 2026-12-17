package com.talentOS.talentos.application.repository;

import java.util.UUID;

import org.springframework.data.jpa.domain.Specification;

import com.talentOS.talentos.application.dto.ApplicationSearchCriteria;
import com.talentOS.talentos.application.entity.Application;
import com.talentOS.talentos.application.entity.ApplicationStage;

public final class ApplicationSpecifications {

    private static final ApplicationStage[] TERMINAL = {ApplicationStage.HIRED, ApplicationStage.REJECTED, ApplicationStage.WITHDRAWN};

    private ApplicationSpecifications() {
    }

    public static Specification<Application> matching(UUID organizationId, ApplicationSearchCriteria criteria) {
        Specification<Application> spec = (root, query, cb) -> cb.equal(root.get("organizationId"), organizationId);
        if (criteria.jobId() != null) {
            // root.get("job").get("id") compares the job_id column directly: no join is needed for the id.
            spec = spec.and((root, query, cb) -> cb.equal(root.get("job").get("id"), criteria.jobId()));
        }
        if (criteria.candidateId() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("candidate").get("id"), criteria.candidateId()));
        }
        if (criteria.stage() != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("stage"), criteria.stage()));
        }
        if (criteria.active() != null) {
            spec = spec.and((root, query, cb) -> criteria.active()
                    ? cb.not(root.get("stage").in((Object[]) TERMINAL))
                    : root.get("stage").in((Object[]) TERMINAL));
        }
        return spec;
    }
}
