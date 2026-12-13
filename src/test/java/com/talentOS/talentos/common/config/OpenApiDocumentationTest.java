package com.talentOS.talentos.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * Guards the published OpenAPI contract that Swagger UI, Postman import and generated clients rely on.
 * Declaring any @ApiResponse on an operation makes springdoc drop its inferred success response,
 * so a missing "200" annotation silently removes the response model from the docs.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OpenApiDocumentationTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void specIsPublicInJsonAndYaml() throws Exception {
        mockMvc.perform(get("/v3/api-docs")).andExpect(status().isOk());
        mockMvc.perform(get("/v3/api-docs.yaml")).andExpect(status().isOk());
    }

    @Test
    void everyOperationDocumentsASuccessResponse() throws Exception {
        Map<String, Map<String, Map<String, Object>>> paths = JsonPath.read(spec(), "$.paths");

        List<String> missing = new ArrayList<>();
        paths.forEach((path, operations) -> operations.forEach((method, operation) -> {
            @SuppressWarnings("unchecked")
            Map<String, Object> responses = (Map<String, Object>) operation.get("responses");
            if (responses.keySet().stream().noneMatch(code -> code.startsWith("2"))) {
                missing.add(method.toUpperCase() + " " + path);
            }
        }));

        assertThat(missing).as("operations without a 2xx response").isEmpty();
    }

    @Test
    void protectedOperationsDocument401And403ButPublicOnesDoNot() throws Exception {
        String spec = spec();

        Map<String, Object> usersGet = JsonPath.read(spec, "$.paths['/api/v1/users/{id}'].get.responses");
        assertThat(usersGet.keySet()).contains("200", "401", "403", "404");

        Map<String, Object> me = JsonPath.read(spec, "$.paths['/api/v1/auth/me'].get.responses");
        assertThat(me.keySet()).contains("200", "401").doesNotContain("403");

        // Public endpoints never get the generic "role not allowed" 403...
        Map<String, Object> refresh = JsonPath.read(spec, "$.paths['/api/v1/auth/refresh'].post.responses");
        assertThat(refresh.keySet()).doesNotContain("403");
        // ...login only has its own, specific 403 (correct password, email not verified yet).
        String login403 = JsonPath.read(spec, "$.paths['/api/v1/auth/login'].post.responses['403'].description");
        assertThat(login403).contains("EMAIL_NOT_VERIFIED").doesNotContain("role");

        List<Object> healthSecurity = JsonPath.read(spec, "$.paths['/api/v1/health'].get.security");
        assertThat(healthSecurity).as("health is public").isEmpty();
    }

    private String spec() throws Exception {
        return mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
    }
}
