package com.talentOS.talentos.application.service;

import java.time.Clock;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.application.dto.AdvanceApplicationRequest;
import com.talentOS.talentos.application.dto.ApplicationDetailResponse;
import com.talentOS.talentos.application.dto.ApplicationResponse;
import com.talentOS.talentos.application.dto.ApplicationSearchCriteria;
import com.talentOS.talentos.application.dto.CreateApplicationRequest;
import com.talentOS.talentos.application.dto.PipelineResponse;
import com.talentOS.talentos.application.entity.Application;
import com.talentOS.talentos.application.entity.ApplicationStage;
import com.talentOS.talentos.application.mapper.ApplicationMapper;
import com.talentOS.talentos.application.repository.ApplicationRepository;
import com.talentOS.talentos.application.repository.ApplicationSpecifications;
import com.talentOS.talentos.candidate.entity.Candidate;
import com.talentOS.talentos.candidate.repository.CandidateRepository;
import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.common.exception.ConflictException;
import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.common.persistence.ConstraintViolations;
import com.talentOS.talentos.common.persistence.SortWhitelist;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.job.entity.Job;
import com.talentOS.talentos.job.entity.JobStatus;
import com.talentOS.talentos.job.repository.JobRepository;

/**
 * The pipeline. Like JobService it is thin: load (tenant-scoped), let the aggregate decide, flush.
 * The application module depends on job and candidate; they never depend on it (they publish events instead).
 */
@Service
@Transactional(readOnly = true)
public class ApplicationService {

    static final Set<String> SORTABLE_FIELDS = Set.of("stage", "stageChangedAt", "createdAt", "updatedAt");
    private static final String ONE_PER_CANDIDATE_AND_JOB = "uk_applications_candidate_job_not_withdrawn";

    private final ApplicationRepository applicationRepository;
    private final CandidateRepository candidateRepository;
    private final JobRepository jobRepository;
    private final Clock clock;

    public ApplicationService(ApplicationRepository applicationRepository, CandidateRepository candidateRepository,
                              JobRepository jobRepository, Clock clock) {
        this.applicationRepository = applicationRepository;
        this.candidateRepository = candidateRepository;
        this.jobRepository = jobRepository;
        this.clock = clock;
    }

    @Transactional
    public ApplicationDetailResponse create(AuthenticatedUser actor, CreateApplicationRequest request) {
        Candidate candidate = candidateRepository.findByIdAndOrganizationId(request.candidateId(), actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidate", request.candidateId()));
        Job job = jobRepository.findByIdAndOrganizationId(request.jobId(), actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Job", request.jobId()));
        if (job.getStatus() != JobStatus.PUBLISHED) {
            throw new BusinessRuleException("Applications are only accepted for published jobs (this job is %s)"
                    .formatted(job.getStatus()));
        }
        applicationRepository.findFirstByCandidateIdAndJobIdAndStageNot(candidate.getId(), job.getId(), ApplicationStage.WITHDRAWN)
                .ifPresent(existing -> {
                    throw blockedBy(existing.getStage());
                });

        Application application = new Application(candidate, job, actor.userId(), blankToNull(request.note()), clock.instant());
        try {
            applicationRepository.saveAndFlush(application);
        } catch (DataIntegrityViolationException ex) {
            // Two requests for the same pair at the same moment: the partial unique index lets only one through.
            if (ConstraintViolations.isViolationOf(ex, ONE_PER_CANDIDATE_AND_JOB)) {
                throw new ConflictException("This candidate already has an application for this job");
            }
            throw ex;
        }
        return ApplicationMapper.toDetail(application);
    }

    public PageResponse<ApplicationResponse> search(AuthenticatedUser actor, ApplicationSearchCriteria criteria,
                                                    Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORTABLE_FIELDS);
        return PageResponse.from(applicationRepository
                .findAll(ApplicationSpecifications.matching(actor.organizationId(), criteria), pageable)
                .map(ApplicationMapper::toResponse));
    }

    public ApplicationDetailResponse get(AuthenticatedUser actor, UUID applicationId) {
        return ApplicationMapper.toDetail(find(actor, applicationId));
    }

    @Transactional
    public ApplicationDetailResponse advance(AuthenticatedUser actor, UUID applicationId, AdvanceApplicationRequest request) {
        Application application = find(actor, applicationId);
        application.advanceTo(request.stage(), actor.userId(), blankToNull(request.note()), clock.instant());
        return flushed(application);
    }

    @Transactional
    public ApplicationDetailResponse reject(AuthenticatedUser actor, UUID applicationId, String reason) {
        Application application = find(actor, applicationId);
        application.reject(actor.userId(), blankToNull(reason), clock.instant());
        return flushed(application);
    }

    @Transactional
    public ApplicationDetailResponse withdraw(AuthenticatedUser actor, UUID applicationId, String reason) {
        Application application = find(actor, applicationId);
        application.withdraw(actor.userId(), blankToNull(reason), clock.instant());
        return flushed(application);
    }

    /** Counts per stage for one job, every stage present (EnumMap keeps pipeline order). */
    public PipelineResponse pipeline(AuthenticatedUser actor, UUID jobId) {
        jobRepository.findByIdAndOrganizationId(jobId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Job", jobId));
        Map<ApplicationStage, Long> stages = new EnumMap<>(ApplicationStage.class);
        for (ApplicationStage stage : ApplicationStage.values()) {
            stages.put(stage, 0L);
        }
        applicationRepository.countByStage(jobId, actor.organizationId())
                .forEach(count -> stages.put(count.getStage(), count.getTotal()));
        long total = stages.values().stream().mapToLong(Long::longValue).sum();
        long active = stages.entrySet().stream().filter(e -> !e.getKey().isTerminal()).mapToLong(Map.Entry::getValue).sum();
        return new PipelineResponse(jobId, stages, active, total);
    }

    // ---- helpers --------------------------------------------------------------------------

    /** Flush now: the UPDATE + @Version check happen here, so a concurrent move becomes a clean 409. */
    private ApplicationDetailResponse flushed(Application application) {
        applicationRepository.flush();
        return ApplicationMapper.toDetail(application);
    }

    private Application find(AuthenticatedUser actor, UUID applicationId) {
        return applicationRepository.findByIdAndOrganizationId(applicationId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Application", applicationId));
    }

    private static ConflictException blockedBy(ApplicationStage existing) {
        return existing == ApplicationStage.REJECTED
                ? new ConflictException("This candidate was rejected for this job and cannot apply to it again")
                : new ConflictException("This candidate already has an application for this job (%s)".formatted(existing));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.strip();
    }
}
