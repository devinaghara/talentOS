package com.talentOS.talentos.candidate.service;

import org.springframework.core.io.Resource;

import com.talentOS.talentos.candidate.entity.ResumeFormat;

/** What the controller needs to stream a resume: bytes plus the metadata for the response headers. */
public record ResumeDownload(String fileName, ResumeFormat format, long sizeBytes, Resource content) {
}
