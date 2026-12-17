package com.talentos.candidate.service;

import org.springframework.core.io.Resource;

import com.talentos.candidate.entity.ResumeFormat;

/** What the controller needs to stream a resume: bytes plus the metadata for the response headers. */
public record ResumeDownload(String fileName, ResumeFormat format, long sizeBytes, Resource content) {
}
