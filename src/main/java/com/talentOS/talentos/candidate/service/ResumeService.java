package com.talentOS.talentos.candidate.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.candidate.dto.ResumeResponse;
import com.talentOS.talentos.candidate.entity.Candidate;
import com.talentOS.talentos.candidate.entity.CandidateResume;
import com.talentOS.talentos.candidate.entity.ResumeFormat;
import com.talentOS.talentos.candidate.mapper.CandidateMapper;
import com.talentOS.talentos.candidate.repository.CandidateResumeRepository;
import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.ErrorCode;
import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.storage.FileStorage;
import com.talentOS.talentos.common.storage.StorageTransactions;

@Service
@Transactional(readOnly = true)
@EnableConfigurationProperties(CandidateProperties.class)
public class ResumeService {

    private static final Logger log = LoggerFactory.getLogger(ResumeService.class);

    private final CandidateService candidateService;
    private final CandidateResumeRepository resumeRepository;
    private final FileStorage fileStorage;
    private final AuditService auditService;
    private final CandidateProperties properties;

    public ResumeService(CandidateService candidateService, CandidateResumeRepository resumeRepository,
                         FileStorage fileStorage, AuditService auditService, CandidateProperties properties) {
        this.candidateService = candidateService;
        this.resumeRepository = resumeRepository;
        this.fileStorage = fileStorage;
        this.auditService = auditService;
        this.properties = properties;
    }

    /**
     * Order matters: everything that can reject the upload (size, real file type) happens on a private temp file
     * BEFORE anything is stored. Only an accepted file reaches FileStorage, and if the transaction then fails,
     * the stored copy is removed again (deleteOnRollback).
     */
    @Transactional
    public ResumeResponse upload(AuthenticatedUser actor, UUID candidateId, MultipartFile file) {
        Candidate candidate = candidateService.findInOrganization(actor, candidateId);
        if (file == null || file.isEmpty()) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "The uploaded file is empty");
        }
        long maxBytes = properties.resumeMaxSize().toBytes();
        if (file.getSize() > maxBytes) { // the multipart limit normally stops it earlier; this keeps the rule here
            throw new ApiException(ErrorCode.FILE_TOO_LARGE,
                    "Resumes can be at most %d MB".formatted(properties.resumeMaxSize().toMegabytes()));
        }

        Path temp = createTempFile();
        try {
            // Copy (not transferTo): transferTo may MOVE the servlet container's own temp file onto ours, which
            // fails on Windows when the target exists. A stream copy behaves the same everywhere.
            try (InputStream in = file.getInputStream()) {
                Files.copy(in, temp, StandardCopyOption.REPLACE_EXISTING);
            }
            ResumeFormat format = ResumeFiles.detect(temp).orElseThrow(() ->
                    new ApiException(ErrorCode.UNSUPPORTED_FILE_TYPE, "Only PDF and DOCX resumes are accepted"));
            String sha256 = ResumeFiles.sha256(temp);
            String fileName = ResumeFiles.safeFileName(file.getOriginalFilename(), format);

            String key = fileStorage.store("resumes/" + actor.organizationId(), temp);
            StorageTransactions.deleteOnRollback(fileStorage, key);

            CandidateResume resume = resumeRepository.saveAndFlush(new CandidateResume(
                    candidate, actor.userId(), fileName, format, Files.size(temp), sha256, key));
            return CandidateMapper.toResponse(resume);
        } catch (IOException ex) {
            throw new UncheckedIOException("Could not read the uploaded file", ex);
        } finally {
            deleteQuietly(temp);
        }
    }

    /** Newest first: the first entry is the candidate's current resume. */
    public List<ResumeResponse> list(AuthenticatedUser actor, UUID candidateId) {
        candidateService.findInOrganization(actor, candidateId); // 404 for unknown / other tenant's candidate
        return resumeRepository.findAllByCandidateIdAndOrganizationIdOrderByCreatedAtDesc(candidateId, actor.organizationId())
                .stream().map(CandidateMapper::toResponse).toList();
    }

    /** Read-write transaction on purpose: it writes the RESUME_DOWNLOADED audit entry. */
    @Transactional
    public ResumeDownload download(AuthenticatedUser actor, UUID candidateId, UUID resumeId) {
        CandidateResume resume = find(actor, candidateId, resumeId);
        auditService.record(AuditAction.RESUME_DOWNLOADED, actor.organizationId(), AuditTarget.resume(resumeId),
                "candidateId=" + candidateId);
        return new ResumeDownload(resume.getFileName(), resume.getFormat(), resume.getSizeBytes(),
                fileStorage.load(resume.getStorageKey()));
    }

    @Transactional
    public void delete(AuthenticatedUser actor, UUID candidateId, UUID resumeId) {
        CandidateResume resume = find(actor, candidateId, resumeId);
        resumeRepository.delete(resume);
        StorageTransactions.deleteAfterCommit(fileStorage, resume.getStorageKey());
    }

    private CandidateResume find(AuthenticatedUser actor, UUID candidateId, UUID resumeId) {
        return resumeRepository.findByIdAndCandidateIdAndOrganizationId(resumeId, candidateId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Resume", resumeId));
    }

    private static Path createTempFile() {
        try {
            return Files.createTempFile("talentos-upload-", ".tmp");
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static void deleteQuietly(Path temp) {
        try {
            Files.deleteIfExists(temp);
        } catch (IOException ex) {
            log.warn("Could not delete temporary upload {}: {}", temp, ex.getMessage());
        }
    }
}
