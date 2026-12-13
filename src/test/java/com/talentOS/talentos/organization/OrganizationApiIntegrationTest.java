package com.talentOS.talentos.organization;

import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.auth.service.AccessTokenService;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * Full stack: HTTP (MockMvc) → security filters → controller → service → repository → PostgreSQL (talentos_test).
 * @Transactional rolls back after each test, so tests never see each other's data.
 *
 * <p>These are platform-admin endpoints. No SUPER_ADMIN account can be created yet (Admin milestone),
 * so the test mints a SUPER_ADMIN access token directly with the real signing key.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OrganizationApiIntegrationTest {

    private static final String BASE = "/api/v1/organizations";
    private static final String UUID_V7 = "^[0-9a-f]{8}-[0-9a-f]{4}-7[0-9a-f]{3}-[0-9a-f]{4}-[0-9a-f]{12}$";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessTokenService accessTokenService;

    private String superAdminToken;

    @BeforeEach
    void mintSuperAdminToken() {
        superAdminToken = accessTokenService.issue(UUID.randomUUID(), null, "SUPER_ADMIN").value();
    }

    @Test
    void requiresAuthentication() throws Exception {
        mockMvc.perform(MockMvcRequestBuilders.get(BASE))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
                .andExpect(jsonPath("$.message").value("Authentication required"));
    }

    @Test
    void organizationAdminsCannotManageTenants() throws Exception {
        String orgAdminToken = accessTokenService.issue(UUID.randomUUID(), UUID.randomUUID(), "ORG_ADMIN").value();

        mockMvc.perform(MockMvcRequestBuilders.get(BASE).header(HttpHeaders.AUTHORIZATION, "Bearer " + orgAdminToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    // Request builders that always carry the SUPER_ADMIN token (shadow MockMvcRequestBuilders.get/post/...).
    private MockHttpServletRequestBuilder get(String url) {
        return MockMvcRequestBuilders.get(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken);
    }

    private MockHttpServletRequestBuilder post(String url) {
        return MockMvcRequestBuilders.post(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken);
    }

    private MockHttpServletRequestBuilder put(String url) {
        return MockMvcRequestBuilders.put(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken);
    }

    private MockHttpServletRequestBuilder delete(String url) {
        return MockMvcRequestBuilders.delete(url).header(HttpHeaders.AUTHORIZATION, "Bearer " + superAdminToken);
    }

    @Test
    void fullLifecycle() throws Exception {
        String id = create("{\"name\": \"Acme Corp\"}");

        mockMvc.perform(get(BASE + "/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("acme-corp"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(put(BASE + "/" + id).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Acme Corporation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Acme Corporation"))
                .andExpect(jsonPath("$.slug").value("acme-corp")); // slug is immutable

        mockMvc.perform(post(BASE + "/" + id + "/suspend"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUSPENDED"));

        mockMvc.perform(post(BASE + "/" + id + "/suspend"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"))
                .andExpect(jsonPath("$.message").value("Only an active organization can be suspended"));

        mockMvc.perform(post(BASE + "/" + id + "/activate"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));

        mockMvc.perform(delete(BASE + "/" + id))
                .andExpect(status().isNoContent());

        mockMvc.perform(get(BASE + "/" + id))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"));

        mockMvc.perform(delete(BASE + "/" + id))
                .andExpect(status().isNotFound());
    }

    @Test
    void createReturns201WithLocationAndUuidV7() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Globex\", \"slug\": \"globex-hq\"}"))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", matchesPattern(".*/api/v1/organizations/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.id").value(matchesPattern(UUID_V7)))
                .andExpect(jsonPath("$.slug").value("globex-hq"))
                .andExpect(jsonPath("$.createdAt").exists());
    }

    @Test
    void duplicateSlugIsConflictEvenAfterSoftDelete() throws Exception {
        String id = create("{\"name\": \"Initech\"}");

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Initech\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Organization slug 'initech' is already taken"));

        mockMvc.perform(delete(BASE + "/" + id)).andExpect(status().isNoContent());

        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Initech\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void invalidCreateRequestReportsEveryField() throws Exception {
        mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"   \", \"slug\": \"Bad Slug!\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[?(@.field == 'name')].message").value("Name is required"))
                .andExpect(jsonPath("$.errors[?(@.field == 'slug')]").exists());
    }

    @Test
    void listIsPaginatedSortedAndFilterable() throws Exception {
        // The table is shared with tests that really commit (auth, users, matrix...), so never assume it is
        // empty: measure relative to a baseline, and sort newest-first so this test's rows come first.
        int before = totalElements(get(BASE));

        create("{\"name\": \"Charlie Co\"}");
        String alphaId = create("{\"name\": \"Alpha Co\"}");
        create("{\"name\": \"Bravo Co\"}");
        String deletedId = create("{\"name\": \"Zulu Co\"}");
        mockMvc.perform(post(BASE + "/" + alphaId + "/suspend")).andExpect(status().isOk());
        mockMvc.perform(delete(BASE + "/" + deletedId)).andExpect(status().isNoContent());

        mockMvc.perform(get(BASE).param("size", "2").param("sort", "createdAt,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content", hasSize(2)))
                .andExpect(jsonPath("$.content[0].name").value("Bravo Co")) // newest visible (Zulu is deleted)
                .andExpect(jsonPath("$.content[1].name").value("Alpha Co"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(before + 3)); // 4 created, the deleted one is excluded

        mockMvc.perform(get(BASE).param("status", "SUSPENDED").param("size", "1").param("sort", "createdAt,desc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].name").value("Alpha Co"));
    }

    private int totalElements(MockHttpServletRequestBuilder request) throws Exception {
        return JsonPath.read(mockMvc.perform(request).andReturn().getResponse().getContentAsString(), "$.totalElements");
    }

    @Test
    void listRejectsBadParametersAndCapsPageSize() throws Exception {
        mockMvc.perform(get(BASE).param("sort", "deletedAt,desc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get(BASE).param("status", "BANANA"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'status'"));

        mockMvc.perform(get(BASE).param("status", "DELETED"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get(BASE).param("size", "5000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.size").value(100));
    }

    @Test
    void malformedOrUnknownIdIsHandled() throws Exception {
        mockMvc.perform(get(BASE + "/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));

        mockMvc.perform(get(BASE + "/0199e3a0-0000-7000-8000-000000000000"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.path").value(endsWith("/0199e3a0-0000-7000-8000-000000000000")));
    }

    private String create(String json) throws Exception {
        String body = mockMvc.perform(post(BASE).contentType(MediaType.APPLICATION_JSON).content(json))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }
}
