package com.talentOS.talentos.candidate.service;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.candidate.dto.CandidateRequest;
import com.talentOS.talentos.candidate.dto.CandidateResponse;
import com.talentOS.talentos.candidate.dto.CandidateSearchCriteria;
import com.talentOS.talentos.candidate.entity.Candidate;
import com.talentOS.talentos.candidate.entity.CandidateProfile;
import com.talentOS.talentos.candidate.entity.CandidateResume;
import com.talentOS.talentos.candidate.event.CandidateErasureEvent;
import com.talentOS.talentos.candidate.mapper.CandidateMapper;
import com.talentOS.talentos.candidate.repository.CandidateRepository;
import com.talentOS.talentos.candidate.repository.CandidateResumeRepository;
import com.talentOS.talentos.candidate.repository.CandidateSpecifications;
import com.talentOS.talentos.common.exception.ConflictException;
import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.common.persistence.ConstraintViolations;
import com.talentOS.talentos.common.persistence.SortWhitelist;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.storage.FileStorage;
import com.talentOS.talentos.common.storage.StorageTransactions;

/** The organization's talent pool. Same tenant rule as everywhere: lookups by (id, actor's organization). */
@Service
@Transactional(readOnly = true)
public class CandidateService {

    static final Set<String> SORTABLE_FIELDS =
            Set.of("firstName", "lastName", "email", "yearsOfExperience", "createdAt", "updatedAt");
    private static final String UNIQUE_EMAIL = "uk_candidates_org_email";

    private final CandidateRepository candidateRepository;
    private final CandidateResumeRepository resumeRepository;
    private final FileStorage fileStorage;
    private final AuditService auditService;
    private final ApplicationEventPublisher eventPublisher;

    public CandidateService(CandidateRepository candidateRepository, CandidateResumeRepository resumeRepository,
                            FileStorage fileStorage, AuditService auditService, ApplicationEventPublisher eventPublisher) {
        this.candidateRepository = candidateRepository;
        this.resumeRepository = resumeRepository;
        this.fileStorage = fileStorage;
        this.auditService = auditService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public CandidateResponse create(AuthenticatedUser actor, CandidateRequest request) {
        CandidateProfile profile = request.toProfile();
        if (candidateRepository.existsByOrganizationIdAndEmail(actor.organizationId(), profile.email())) {
            throw emailTaken();
        }
        Candidate candidate = new Candidate(actor.organizationId(), actor.userId(), profile);
        return CandidateMapper.toResponse(saveAndFlush(candidate));
    }

    public PageResponse<CandidateResponse> search(AuthenticatedUser actor, CandidateSearchCriteria criteria,
                                                  Pageable pageable) {
        SortWhitelist.require(pageable.getSort(), SORTABLE_FIELDS);
        return PageResponse.from(candidateRepository
                .findAll(CandidateSpecifications.matching(actor.organizationId(), criteria), pageable)
                .map(CandidateMapper::toResponse));
    }

    public CandidateResponse get(AuthenticatedUser actor, UUID candidateId) {
        return CandidateMapper.toResponse(findInOrganization(actor, candidateId));
    }

    @Transactional
    public CandidateResponse update(AuthenticatedUser actor, UUID candidateId, CandidateRequest request) {
        Candidate candidate = findInOrganization(actor, candidateId);
        CandidateProfile profile = request.toProfile();
        if (candidateRepository.existsByOrganizationIdAndEmailAndIdNot(actor.organizationId(), profile.email(), candidateId)) {
            throw emailTaken();
        }
        candidate.update(profile);
        return CandidateMapper.toResponse(saveAndFlush(candidate));
    }

    /**
     * Erasure: other modules' data about the person first (applications, via CandidateErasureEvent), then the
     * profile, every resume row and (after the commit) every resume file. The audit entry records
     * THAT a candidate was deleted and by whom, never who it was: the log must not keep the personal data alive.
     */
    @Transactional
    public void delete(AuthenticatedUser actor, UUID candidateId) {
        Candidate candidate = findInOrganization(actor, candidateId);
        eventPublisher.publishEvent(new CandidateErasureEvent(candidateId, actor.organizationId()));
        List<CandidateResume> resumes =
                resumeRepository.findAllByCandidateIdAndOrganizationIdOrderByCreatedAtDesc(candidateId, actor.organizationId());
        resumeRepository.deleteAll(resumes);
        resumes.forEach(resume -> StorageTransactions.deleteAfterCommit(fileStorage, resume.getStorageKey()));
        candidateRepository.delete(candidate);
        candidateRepository.flush();
        auditService.record(AuditAction.CANDIDATE_DELETED, actor.organizationId(), AuditTarget.candidate(candidateId),
                "resumes=" + resumes.size());
    }

    // ---- helpers --------------------------------------------------------------------------

    Candidate findInOrganization(AuthenticatedUser actor, UUID candidateId) {
        return candidateRepository.findByIdAndOrganizationId(candidateId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Candidate", candidateId));
    }

    /** Pre-checks give the friendly path; the unique constraint settles concurrent requests (same pattern as users). */
    private Candidate saveAndFlush(Candidate candidate) {
        try {
            return candidateRepository.saveAndFlush(candidate);
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.isViolationOf(ex, UNIQUE_EMAIL)) {
                throw emailTaken();
            }
            throw ex;
        }
    }

    private static ConflictException emailTaken() {
        return new ConflictException("A candidate with this email already exists in your organization");
    }
}
