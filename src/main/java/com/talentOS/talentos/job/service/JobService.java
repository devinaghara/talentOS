package com.talentOS.talentos.job.service;

import java.time.Clock;
import java.util.Set;
import java.util.UUID;

import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.common.persistence.SortWhitelist;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.job.dto.JobRequest;
import com.talentOS.talentos.job.dto.JobResponse;
import com.talentOS.talentos.job.dto.JobSearchCriteria;
import com.talentOS.talentos.job.entity.Job;
import com.talentOS.talentos.job.entity.JobDetails;
import com.talentOS.talentos.job.mapper.JobMapper;
import com.talentOS.talentos.job.repository.JobRepository;
import com.talentOS.talentos.job.repository.JobSpecifications;

/**
 * Jobs of the caller's organization. The service is deliberately thin: it loads, delegates the decision to the
 * entity (which knows the lifecycle rules), and saves. Business rules never live in controllers.
 *
 * <p>Tenant isolation: every lookup is by (id, actor's organization), so another tenant's job is a 404.
 */
@Service
@Transactional(readOnly = true)
public class JobService {

    static final Set<String> SORTABLE_FIELDS =
            Set.of("title", "status", "employmentType", "workplaceType", "createdAt", "updatedAt", "publishedAt");

    private final JobRepository jobRepository;
    private final Clock clock;

    public JobService(JobRepository jobRepository, Clock clock) {
        this.jobRepository = jobRepository;
        this.clock = clock;
    }

    @Transactional
    public JobResponse create(AuthenticatedUser actor, JobRequest request) {
        return create(actor, request.toDetails());
    }

    /** Also used by templates: a job created from a template is an ordinary new draft. */
    @Transactional
    public JobResponse create(AuthenticatedUser actor, JobDetails details) {
        Job job = jobRepository.saveAndFlush(new Job(actor.organizationId(), actor.userId(), details));
        return JobMapper.toResponse(job);
    }

    public PageResponse<JobResponse> search(AuthenticatedUser actor, JobSearchCriteria criteria, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORTABLE_FIELDS);
        return PageResponse.from(jobRepository
                .findAll(JobSpecifications.matching(actor.organizationId(), criteria), pageable)
                .map(JobMapper::toResponse));
    }

    public JobResponse get(AuthenticatedUser actor, UUID jobId) {
        return JobMapper.toResponse(findInOrganization(actor, jobId));
    }

    @Transactional
    public JobResponse update(AuthenticatedUser actor, UUID jobId, JobRequest request) {
        Job job = findInOrganization(actor, jobId);
        job.update(request.toDetails());
        return flushed(job);
    }

    @Transactional
    public JobResponse publish(AuthenticatedUser actor, UUID jobId) {
        Job job = findInOrganization(actor, jobId);
        job.publish(clock.instant());
        return flushed(job);
    }

    @Transactional
    public JobResponse unpublish(AuthenticatedUser actor, UUID jobId) {
        Job job = findInOrganization(actor, jobId);
        job.unpublish();
        return flushed(job);
    }

    @Transactional
    public JobResponse close(AuthenticatedUser actor, UUID jobId) {
        Job job = findInOrganization(actor, jobId);
        job.close(clock.instant());
        return flushed(job);
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID jobId) {
        Job job = findInOrganization(actor, jobId);
        job.requireDeletable();
        jobRepository.delete(job);
    }

    // ---- helpers --------------------------------------------------------------------------

    /**
     * Dirty checking would write the changes at commit anyway. Flushing first makes the UPDATE (and its
     * optimistic-lock version check) happen NOW, so the response shows the new updatedAt and a concurrent-edit
     * conflict becomes a 409 instead of an error after the response was already decided.
     */
    private JobResponse flushed(Job job) {
        jobRepository.flush();
        return JobMapper.toResponse(job);
    }

    private Job findInOrganization(AuthenticatedUser actor, UUID jobId) {
        return jobRepository.findByIdAndOrganizationId(jobId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Job", jobId));
    }
}
