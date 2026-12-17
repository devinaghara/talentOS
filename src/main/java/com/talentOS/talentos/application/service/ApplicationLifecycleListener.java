package com.talentOS.talentos.application.service;

import java.time.Clock;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.application.entity.Application;
import com.talentOS.talentos.application.entity.ApplicationStage;
import com.talentOS.talentos.application.repository.ApplicationRepository;
import com.talentOS.talentos.candidate.event.CandidateErasureEvent;
import com.talentOS.talentos.job.event.JobClosedEvent;

/**
 * Reacts to facts announced by the job and candidate modules.
 *
 * <p>Plain {@code @EventListener} (not {@code @TransactionalEventListener(AFTER_COMMIT)} like the 4.9 emails):
 * these listeners must run INSIDE the publisher's transaction, so that "job closed" and "its applications rejected"
 * (or "candidate deleted" and "their applications erased") are one atomic change. MANDATORY makes that explicit:
 * publishing either event outside a transaction is a bug and fails immediately.
 */
@Component
public class ApplicationLifecycleListener {

    static final String JOB_CLOSED_REASON = "Job closed";
    private static final EnumSet<ApplicationStage> ACTIVE = EnumSet.complementOf(
            EnumSet.of(ApplicationStage.HIRED, ApplicationStage.REJECTED, ApplicationStage.WITHDRAWN));

    private final ApplicationRepository applicationRepository;
    private final Clock clock;

    public ApplicationLifecycleListener(ApplicationRepository applicationRepository, Clock clock) {
        this.applicationRepository = applicationRepository;
        this.clock = clock;
    }

    /** Your decision for 7.3: closing a job rejects everyone still in its pipeline, recorded in each history. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onJobClosed(JobClosedEvent event) {
        Instant now = clock.instant();
        List<Application> open = applicationRepository.findAllByJobIdAndOrganizationIdAndStageIn(
                event.jobId(), event.organizationId(), ACTIVE);
        open.forEach(application -> application.reject(event.closedByUserId(), JOB_CLOSED_REASON, now));
        applicationRepository.flush();
    }

    /** Erasure: applications and (cascade) their histories go before the candidate row does. */
    @EventListener
    @Transactional(propagation = Propagation.MANDATORY)
    public void onCandidateErasure(CandidateErasureEvent event) {
        applicationRepository.deleteAll(
                applicationRepository.findAllByCandidateIdAndOrganizationId(event.candidateId(), event.organizationId()));
        applicationRepository.flush();
    }
}
