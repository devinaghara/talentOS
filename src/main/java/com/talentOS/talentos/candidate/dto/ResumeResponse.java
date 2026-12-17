package com.talentOS.talentos.candidate.dto;

import java.time.Instant;
import java.util.UUID;

import com.talentOS.talentos.candidate.entity.ResumeFormat;

/** Metadata only. The storage key is internal and never leaves the server; download goes through the API. */
public record ResumeResponse(
        UUID id,
        UUID candidateId,
        String fileName,
        ResumeFormat format,
        String contentType,
        long sizeBytes,
        String sha256,
        UUID uploadedByUserId,
        Instant uploadedAt
) {
}
