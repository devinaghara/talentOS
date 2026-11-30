package com.talentOS.talentos.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;

import com.talentOS.talentos.common.security.RequiresPermission;

/**
 * API-level metadata shown at the top of Swagger UI.
 * Endpoint-level docs live on the controllers via @Tag / @Operation / @ApiResponse.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";
    private static final String ERROR_SCHEMA_REF = "#/components/schemas/ApiErrorResponse";
    /** Any authenticated caller may use it, so a valid token never gets 403 here. */
    private static final String ANY_AUTHENTICATED_PATH = "/api/v1/auth/me";

    /** Every operation requires a bearer token unless it opts out with @SecurityRequirements (empty). */
    @Bean
    public OpenAPI talentosOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TalentOS API")
                        .version("v1")
                        .description("AI Talent Intelligence & Workforce Planning SaaS. "
                                + "Log in via POST /api/v1/auth/login, then click 'Authorize' and paste the accessToken."))
                .components(new Components().addSecuritySchemes(BEARER_SCHEME, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(BEARER_SCHEME));
    }

    /**
     * 401/403 are produced by the security filter chain, not by controller code, so no controller
     * annotation mentions them. This adds them to every operation that requires a token, instead of
     * repeating the same two @ApiResponse lines on every endpoint.
     */
    @Bean
    public OpenApiCustomizer securityErrorResponses() {
        return openApi -> openApi.getPaths().forEach((path, item) -> item.readOperations().forEach(operation -> {
            if (!requiresToken(operation)) {
                return;
            }
            ApiResponses responses = operation.getResponses();
            responses.putIfAbsent("401", errorResponse("Missing, invalid or expired access token"));
            if (!ANY_AUTHENTICATED_PATH.equals(path)) {
                responses.putIfAbsent("403", errorResponse("Your role is not allowed to perform this action"));
            }
        }));
    }

    /**
     * Documents each endpoint's required permission from its @RequiresPermission (method or class level),
     * so Swagger can never drift from what is actually enforced. Also exposed as the "x-required-permission"
     * extension for tools and generated clients.
     */
    @Bean
    public OperationCustomizer requiredPermissionDocumentation() {
        return (operation, handlerMethod) -> {
            RequiresPermission required = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getMethod(), RequiresPermission.class);
            if (required == null) {
                required = AnnotatedElementUtils.findMergedAnnotation(handlerMethod.getBeanType(), RequiresPermission.class);
            }
            if (required != null) {
                String note = "**Requires permission:** `" + required.value().name() + "`";
                operation.setDescription(operation.getDescription() == null ? note : operation.getDescription() + "\n\n" + note);
                operation.addExtension("x-required-permission", required.value().name());
            }
            return operation;
        };
    }

    /** No security list = inherits the global bearer requirement; an empty list = public (@SecurityRequirements). */
    private static boolean requiresToken(Operation operation) {
        return operation.getSecurity() == null || !operation.getSecurity().isEmpty();
    }

    private static ApiResponse errorResponse(String description) {
        return new ApiResponse()
                .description(description)
                .content(new Content().addMediaType("application/json",
                        new MediaType().schema(new Schema<>().$ref(ERROR_SCHEMA_REF))));
    }
}
