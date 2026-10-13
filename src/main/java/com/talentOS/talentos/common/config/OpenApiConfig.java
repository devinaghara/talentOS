package com.talentOS.talentos.common.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * API-level metadata shown at the top of Swagger UI.
 * Endpoint-level docs live on the controllers via @Tag / @Operation / @ApiResponse.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI talentosOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("TalentOS API")
                        .version("v1")
                        .description("AI Talent Intelligence & Workforce Planning SaaS"));
    }
}
