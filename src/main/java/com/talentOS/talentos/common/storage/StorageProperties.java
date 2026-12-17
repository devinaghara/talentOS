package com.talentOS.talentos.common.storage;

import java.nio.file.Path;

import jakarta.validation.constraints.NotNull;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** {@code talentos.storage.*}: where the local adapter keeps files. */
@Validated
@ConfigurationProperties(prefix = "talentos.storage")
public record StorageProperties(@NotNull Path localRoot) {
}
