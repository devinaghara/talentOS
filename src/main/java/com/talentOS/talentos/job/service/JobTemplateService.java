package com.talentOS.talentos.job.service;

import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.common.exception.ConflictException;
import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.common.persistence.ConstraintViolations;
import com.talentOS.talentos.common.persistence.SortWhitelist;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.job.dto.JobResponse;
import com.talentOS.talentos.job.dto.JobTemplateRequest;
import com.talentOS.talentos.job.dto.JobTemplateResponse;
import com.talentOS.talentos.job.entity.JobTemplate;
import com.talentOS.talentos.job.mapper.JobMapper;
import com.talentOS.talentos.job.repository.JobTemplateRepository;

@Service
@Transactional(readOnly = true)
public class JobTemplateService {

    static final Set<String> SORTABLE_FIELDS = Set.of("name", "createdAt", "updatedAt");
    private static final String UNIQUE_NAME = "uk_job_templates_org_name";

    private final JobTemplateRepository templateRepository;
    private final JobService jobService;

    public JobTemplateService(JobTemplateRepository templateRepository, JobService jobService) {
        this.templateRepository = templateRepository;
        this.jobService = jobService;
    }

    @Transactional
    public JobTemplateResponse create(AuthenticatedUser actor, JobTemplateRequest request) {
        String name = request.name().strip();
        if (templateRepository.existsByOrganizationIdAndNameIgnoreCase(actor.organizationId(), name)) {
            throw nameTaken(name);
        }
        JobTemplate template = new JobTemplate(actor.organizationId(), name, request.job().toDetails());
        return JobMapper.toResponse(saveAndFlush(template, name));
    }

    public PageResponse<JobTemplateResponse> list(AuthenticatedUser actor, Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORTABLE_FIELDS);
        return PageResponse.from(templateRepository.findAllByOrganizationId(actor.organizationId(), pageable)
                .map(JobMapper::toResponse));
    }

    public JobTemplateResponse get(AuthenticatedUser actor, UUID templateId) {
        return JobMapper.toResponse(findInOrganization(actor, templateId));
    }

    @Transactional
    public JobTemplateResponse update(AuthenticatedUser actor, UUID templateId, JobTemplateRequest request) {
        JobTemplate template = findInOrganization(actor, templateId);
        String name = request.name().strip();
        if (templateRepository.existsByOrganizationIdAndNameIgnoreCaseAndIdNot(actor.organizationId(), name, templateId)) {
            throw nameTaken(name);
        }
        template.update(name, request.job().toDetails());
        return JobMapper.toResponse(saveAndFlush(template, name));
    }

    /** Jobs created from the template are copies, so deleting it affects nothing else. */
    @Transactional
    public void delete(AuthenticatedUser actor, UUID templateId) {
        templateRepository.delete(findInOrganization(actor, templateId));
    }

    /** A new DRAFT job pre-filled from the template; the recruiter edits and publishes it like any other job. */
    @Transactional
    public JobResponse createJob(AuthenticatedUser actor, UUID templateId) {
        JobTemplate template = findInOrganization(actor, templateId);
        return jobService.create(actor, template.details());
    }

    // ---- helpers --------------------------------------------------------------------------

    /**
     * The exists-check above gives a friendly 409 in the normal case, but two concurrent requests can both pass
     * it. The unique index is the real guarantee; its violation (and only that one) is translated to the same 409.
     */
    private JobTemplate saveAndFlush(JobTemplate template, String name) {
        try {
            return templateRepository.saveAndFlush(template);
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.isViolationOf(ex, UNIQUE_NAME)) {
                throw nameTaken(name);
            }
            throw ex;
        }
    }

    private JobTemplate findInOrganization(AuthenticatedUser actor, UUID templateId) {
        return templateRepository.findByIdAndOrganizationId(templateId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Job template", templateId));
    }

    private static ConflictException nameTaken(String name) {
        return new ConflictException("A job template named '%s' already exists".formatted(name));
    }
}
