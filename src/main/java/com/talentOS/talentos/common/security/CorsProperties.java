package com.talentOS.talentos.common.security;

import java.util.List;

import jakarta.validation.constraints.NotEmpty;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/** Browser origins allowed to call the API (e.g. the Angular app). A comma-separated value binds to the list. */
@Validated
@ConfigurationProperties(prefix = "talentos.security.cors")
public record CorsProperties(@NotEmpty List<String> allowedOrigins) {
}
