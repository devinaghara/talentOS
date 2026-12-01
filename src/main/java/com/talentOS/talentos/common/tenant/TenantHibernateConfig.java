package com.talentOS.talentos.common.tenant;

import org.hibernate.cfg.MultiTenancySettings;
import org.springframework.boot.hibernate.autoconfigure.HibernatePropertiesCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Hands our Spring-managed resolver to Hibernate. Hibernate is not a Spring bean itself, so we pass
 * the resolver instance through the properties Spring Boot uses to build the EntityManagerFactory.
 */
@Configuration
public class TenantHibernateConfig {

    @Bean
    HibernatePropertiesCustomizer tenantIdentifierResolverCustomizer(TenantIdentifierResolver resolver) {
        return properties -> properties.put(MultiTenancySettings.MULTI_TENANT_IDENTIFIER_RESOLVER, resolver);
    }
}
