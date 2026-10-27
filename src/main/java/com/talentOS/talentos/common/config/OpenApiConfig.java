package com.talentOS.talentos.common.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API-level metadata shown at the top of Swagger UI.
 * Endpoint-level docs live on the controllers via @Tag / @Operation / @ApiResponse.
 */
@Configuration
public class OpenApiConfig {

    private static final String BEARER_SCHEME = "bearerAuth";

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
}
