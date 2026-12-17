package com.talentOS.talentos.organization;

import static org.hamcrest.Matchers.contains;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/** Tenant self-service on the caller's own organization, plus /auth/me permissions. */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CurrentOrganizationApiIntegrationTest {

    private static final String CURRENT = "/api/v1/organizations/current";

    @Autowired
    private MockMvc mockMvc;

    private AuthTestClient auth;
    private String id;
    private Session admin;
    private Session recruiter;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthTestClient(mockMvc);
        id = AuthTestClient.unique();
        admin = auth.register("Own Org " + id, "admin-" + id + "@own.com");
        String recruiterEmail = "recruiter-" + id + "@own.com";
        mockMvc.perform(post("/api/v1/users").header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "%s", "firstName": "R", "lastName": "C", "role": "RECRUITER", "password": "%s"}
                                """.formatted(recruiterEmail, AuthTestClient.PASSWORD)))
                .andExpect(status().isCreated());
        auth.verifyEmail(recruiterEmail);
        recruiter = auth.login(recruiterEmail, AuthTestClient.PASSWORD);
    }

    @Test
    void everyMemberCanViewTheirOwnOrganization() throws Exception {
        mockMvc.perform(get(CURRENT).header(HttpHeaders.AUTHORIZATION, recruiter.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.slug").value("own-org-" + id))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void onlyOrganizationManagersCanRenameIt() throws Exception {
        mockMvc.perform(put(CURRENT).header(HttpHeaders.AUTHORIZATION, recruiter.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"Hijacked\"}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(put(CURRENT).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"  Own Org Renamed \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Own Org Renamed"))
                .andExpect(jsonPath("$.slug").value("own-org-" + id)); // slug never changes
    }

    @Test
    void renameIsValidated() throws Exception {
        mockMvc.perform(put(CURRENT).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\": \"\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("name"));
    }

    @Test
    void meListsTheCallersEffectivePermissions() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(jsonPath("$.permissions", contains("USER_VIEW", "USER_MANAGE", "ORGANIZATION_VIEW", "ORGANIZATION_MANAGE", "AUDIT_LOG_VIEW",
                        "JOB_VIEW", "JOB_MANAGE", "CANDIDATE_VIEW", "CANDIDATE_MANAGE", "APPLICATION_VIEW", "APPLICATION_MANAGE")));

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, recruiter.bearer()))
                .andExpect(jsonPath("$.permissions", contains("USER_VIEW", "ORGANIZATION_VIEW", "JOB_VIEW", "JOB_MANAGE",
                        "CANDIDATE_VIEW", "CANDIDATE_MANAGE", "APPLICATION_VIEW", "APPLICATION_MANAGE")));
    }

    @Test
    void currentIsNotParsedAsAnOrganizationId() throws Exception {
        // "/current" must reach CurrentOrganizationController, not the platform "/{id}" endpoint
        // (which would answer 400 "Invalid value for parameter 'id'" or 403 for a tenant user).
        mockMvc.perform(get(CURRENT).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk());
    }
}
