package com.talentOS.talentos.candidate.service;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.unit.DataSize;
import org.springframework.validation.annotation.Validated;

/** {@code talentos.candidates.*}. DataSize parses "5MB" from YAML. */
@Validated
@ConfigurationProperties(prefix = "talentos.candidates")
public record CandidateProperties(@NotNull DataSize resumeMaxSize) {
}
