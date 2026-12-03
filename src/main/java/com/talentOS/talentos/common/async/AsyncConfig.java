package com.talentOS.talentos.common.async;

import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * Turns on {@code @Async}. Async methods run on Spring Boot's auto-configured "applicationTaskExecutor"
 * (a bounded thread pool, tunable with {@code spring.task.execution.*}).
 *
 * <p>Async threads have NO request: no SecurityContext and no tenant. Our tenant resolver therefore
 * answers NO_TENANT there (fail closed), so async code must either avoid tenant data (the email sender
 * only gets a ready-made message) or set the tenant explicitly. RabbitMQ consumers (M21) follow the same rule.
 */
@Configuration(proxyBeanMethods = false)
@EnableAsync
public class AsyncConfig {
}
