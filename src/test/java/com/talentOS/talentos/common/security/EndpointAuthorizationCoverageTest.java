package com.talentOS.talentos.common.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * "Deny by default" for method security. Spring has no global switch that says "every endpoint must
 * declare a permission", so forgetting @RequiresPermission silently opens an endpoint to ANY logged-in
 * user. This test inspects every real /api endpoint in the running application and fails the build if
 * one has neither a permission (method or class level) nor an explicit, reviewed exemption below.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@ActiveProfiles("test")
class EndpointAuthorizationCoverageTest {

    /** Endpoints that intentionally have no permission. Adding one here is a security review decision. */
    private static final Set<String> EXEMPT = Set.of(
            // public (permitAll in SecurityConfig)
            "POST /api/v1/auth/register",
            "POST /api/v1/auth/login",
            "POST /api/v1/auth/refresh",
            "POST /api/v1/auth/logout",
            "POST /api/v1/auth/verify-email",
            "POST /api/v1/auth/verify-email/resend",
            "POST /api/v1/auth/password-reset",
            "POST /api/v1/auth/password-reset/confirm",
            "GET /api/v1/health",
            // any authenticated caller, by design: "who am I" must work for every role
            "GET /api/v1/auth/me");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void everyApiEndpointRequiresAPermissionOrIsExplicitlyExempt() {
        List<String> unprotected = new ArrayList<>();

        endpoints().forEach((endpoint, handler) -> {
            if (!EXEMPT.contains(endpoint) && !hasAuthorizationRule(handler)) {
                unprotected.add(endpoint + "  →  " + handler.getShortLogMessage());
            }
        });

        assertThat(unprotected)
                .as("endpoints without @RequiresPermission (add one, or a reviewed EXEMPT entry)")
                .isEmpty();
    }

    @Test
    void exemptionsPointAtRealEndpointsAndCarryNoPermission() {
        Map<String, HandlerMethod> endpoints = endpoints();

        // A stale exemption (endpoint renamed/removed) would silently cover the next endpoint with that path.
        assertThat(endpoints.keySet()).containsAll(EXEMPT);
        EXEMPT.forEach(endpoint -> assertThat(hasAuthorizationRule(endpoints.get(endpoint)))
                .as(endpoint + " is exempt but also declares a permission; remove one of them")
                .isFalse());
    }

    private Map<String, HandlerMethod> endpoints() {
        Map<String, HandlerMethod> result = new TreeMap<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry : handlerMapping.getHandlerMethods().entrySet()) {
            RequestMappingInfo info = entry.getKey();
            Set<String> methods = new HashSet<>();
            info.getMethodsCondition().getMethods().forEach(m -> methods.add(m.name()));
            for (String path : info.getPatternValues()) {
                if (!path.startsWith("/api/")) {
                    continue; // actuator, springdoc, /error are outside our API surface
                }
                for (String method : methods) {
                    result.put(method + " " + path, entry.getValue());
                }
            }
        }
        return result;
    }

    /** @RequiresPermission is meta-annotated with @PreAuthorize, so looking for @PreAuthorize covers both. */
    private static boolean hasAuthorizationRule(HandlerMethod handler) {
        return AnnotatedElementUtils.hasAnnotation(handler.getMethod(), PreAuthorize.class)
                || AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), PreAuthorize.class);
    }
}
