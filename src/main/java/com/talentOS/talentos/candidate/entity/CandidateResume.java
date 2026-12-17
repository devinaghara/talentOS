package com.talentOS.talentos.candidate.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

import com.talentOS.talentos.common.tenant.TenantScopedEntity;

/**
 * Metadata of one uploaded resume. The bytes live in FileStorage under {@link #storageKey}; the database only knows
 * where they are, how big they are and their SHA-256 fingerprint. A candidate can have several resumes over time;
 * the newest is the current one. Resume parsing (M12) will hang its results off this entity.
 */
@Entity
@Table(name = "candidate_resumes")
public class CandidateResume extends TenantScopedEntity {

    public static final int FILE_NAME_MAX_LENGTH = 255;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "candidate_id", nullable = false, updatable = false,
            foreignKey = @ForeignKey(name = "fk_candidate_resumes_candidate"))
    private Candidate candidate;

    /** The uploader's file name, sanitized. Display only: it never becomes a path. */
    @Column(name = "file_name", nullable = false, length = FILE_NAME_MAX_LENGTH)
    private String fileName;

    /** Detected from the file's bytes, never taken from the client's Content-Type header. */
    @Enumerated(EnumType.STRING)
    @Column(name = "format", nullable = false, length = 10)
    private ResumeFormat format;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    /** Hex SHA-256 of the content: integrity check, and spotting the same file uploaded twice. */
    @Column(name = "sha256", nullable = false, length = 64)
    private String sha256;

    @Column(name = "storage_key", nullable = false, updatable = false, length = 200)
    private String storageKey;

    @Column(name = "uploaded_by_user_id", nullable = false, updatable = false)
    private UUID uploadedByUserId;

    protected CandidateResume() {
        // for JPA
    }

    public CandidateResume(Candidate candidate, UUID uploadedByUserId, String fileName, ResumeFormat format,
                           long sizeBytes, String sha256, String storageKey) {
        super(candidate.getOrganizationId());
        this.candidate = candidate;
        this.uploadedByUserId = uploadedByUserId;
        this.fileName = fileName;
        this.format = format;
        this.sizeBytes = sizeBytes;
        this.sha256 = sha256;
        this.storageKey = storageKey;
    }

    public Candidate getCandidate() {
        return candidate;
    }

    public String getFileName() {
        return fileName;
    }

    public ResumeFormat getFormat() {
        return format;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getSha256() {
        return sha256;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public UUID getUploadedByUserId() {
        return uploadedByUserId;
    }
}
