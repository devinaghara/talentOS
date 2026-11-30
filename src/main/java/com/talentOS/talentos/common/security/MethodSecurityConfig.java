package com.talentOS.talentos.common.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.annotation.AnnotationTemplateExpressionDefaults;

/**
 * Turns on @PreAuthorize: Spring wraps every bean that has such annotations in a proxy, and the proxy
 * evaluates the expression against the current Authentication BEFORE the method body runs.
 * If it fails, the method is never called and AccessDeniedException (→ 403) is thrown.
 */
@Configuration
@EnableMethodSecurity
public class MethodSecurityConfig {

    /**
     * Enables {placeholders} in meta-annotations like @RequiresPermission.
     * static: it is a bean-factory-level setting and must exist before method-security proxies are created.
     */
    @Bean
    static AnnotationTemplateExpressionDefaults annotationTemplateExpressionDefaults() {
        return new AnnotationTemplateExpressionDefaults();
    }
}
