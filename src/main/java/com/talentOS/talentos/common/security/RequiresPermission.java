package com.talentOS.talentos.common.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Type-safe shortcut for {@code @PreAuthorize("hasAuthority('USER_MANAGE')")}.
 *
 * <p>This is a meta-annotation: Spring Security sees the @PreAuthorize on it and fills the
 * {@code {value}} placeholder from the annotation attribute (enabled by the
 * AnnotationTemplateExpressionDefaults bean in MethodSecurityConfig). A typo such as
 * {@code Permission.USR_MANAGE} is now a compile error instead of a silently-denied (or allowed) endpoint.
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
@PreAuthorize("hasAuthority('{value}')")
public @interface RequiresPermission {

    Permission value();
}
