package com.talentOS.talentos.audit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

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

import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/** Not @Transactional: these tests are about what really commits (and what rolls back). */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuditLogApiIntegrationTest {

    private static final String AUDIT = "/api/v1/audit-logs";

    @Autowired
    private MockMvc mockMvc;

    private AuthTestClient auth;
    private String id;
    private String adminEmail;
    private Session admin;
    private String adminId;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthTestClient(mockMvc);
        id = AuthTestClient.unique();
        adminEmail = "admin-" + id + "@audit.com";
        admin = auth.register("Audit " + id, adminEmail);
        adminId = JsonPath.read(fetch(admin, "/api/v1/auth/me"), "$.id");
    }

    @Test
    void sensitiveActionsAreRecordedWithActorAndTarget() throws Exception {
        String memberId = createMember("member-" + id + "@audit.com", "RECRUITER");
        mockMvc.perform(put("/api/v1/users/" + memberId).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\": \"M\", \"lastName\": \"M\", \"role\": \"HIRING_MANAGER\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/users/" + memberId + "/disable").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk());

        List<Map<String, Object>> entries = entries(admin, null);

        assertThat(entries).extracting(e -> e.get("action"))
                .contains("ORGANIZATION_REGISTERED", "EMAIL_VERIFIED", "LOGIN_SUCCEEDED", "USER_CREATED", "USER_UPDATED",
                        "USER_DISABLED");
        Map<String, Object> roleChange = single(entries, "USER_UPDATED");
        assertThat(roleChange).containsEntry("actorUserId", adminId)
                .containsEntry("targetType", "USER")
                .containsEntry("targetId", memberId)
                .containsEntry("outcome", "SUCCESS")
                .containsEntry("details", "role RECRUITER -> HIRING_MANAGER");
    }

    @Test
    void failedLoginIsRecordedAlthoughItsTransactionRollsBack() throws Exception {
        auth.loginRaw(adminEmail, "wrong-password-123").andExpect(status().isUnauthorized());

        Map<String, Object> failure = single(entries(admin, "LOGIN_FAILED"), "LOGIN_FAILED");
        assertThat(failure).containsEntry("outcome", "FAILURE")
                .containsEntry("targetId", adminId) // attributed to the attacked account
                .containsEntry("details", "reason=BadCredentialsException");
        assertThat(failure.get("actorUserId")).as("nobody was logged in").isNull();
        assertThat(failure.toString()).doesNotContain("wrong-password-123").doesNotContain(adminEmail);
    }

    @Test
    void refreshTokenReuseIsRecorded() throws Exception {
        auth.refreshRaw(admin.refreshToken()).andExpect(status().isOk());
        auth.refreshRaw(admin.refreshToken()).andExpect(status().isUnauthorized()); // replay

        Session again = auth.login(adminEmail, AuthTestClient.PASSWORD); // the family was revoked; log in again
        Map<String, Object> reuse = single(entries(again, "REFRESH_TOKEN_REUSE_DETECTED"), "REFRESH_TOKEN_REUSE_DETECTED");
        assertThat(reuse).containsEntry("outcome", "FAILURE").containsEntry("targetId", adminId);
    }

    @Test
    void actionsRejectedByABusinessRuleLeaveNoTrace() throws Exception {
        // The only admin tries to demote themselves → 422. The audit entry would have been written in the
        // SAME transaction as the change (MANDATORY), so the rollback removes both: no false "USER_UPDATED".
        mockMvc.perform(put("/api/v1/users/" + adminId).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\": \"T\", \"lastName\": \"O\", \"role\": \"RECRUITER\"}"))
                .andExpect(status().isUnprocessableContent());

        assertThat(entries(admin, "USER_UPDATED")).isEmpty();
    }

    @Test
    void eachOrganizationSeesOnlyItsOwnTrail() throws Exception {
        Session other = auth.register("Other " + id, "admin-" + id + "@other.com");
        String otherOrgId = JsonPath.read(fetch(other, "/api/v1/auth/me"), "$.organization.id");
        String myOrgId = JsonPath.read(fetch(admin, "/api/v1/auth/me"), "$.organization.id");

        List<String> myTargets = JsonPath.read(fetch(admin, AUDIT + "?size=200"), "$.content[*].targetId");
        List<String> otherTargets = JsonPath.read(fetch(other, AUDIT + "?size=200"), "$.content[*].targetId");

        assertThat(myTargets).doesNotContain(otherOrgId);
        assertThat(otherTargets).doesNotContain(myOrgId, adminId);
    }

    @Test
    void onlyOccurredAtIsSortable() throws Exception {
        mockMvc.perform(get(AUDIT).param("sort", "details,asc").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isBadRequest());
    }

    // ---- helpers --------------------------------------------------------------------------

    private String createMember(String email, String role) throws Exception {
        return JsonPath.read(mockMvc.perform(post("/api/v1/users").header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "%s", "firstName": "M", "lastName": "M", "role": "%s", "password": "%s"}
                                """.formatted(email, role, AuthTestClient.PASSWORD)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString(), "$.id");
    }

    private List<Map<String, Object>> entries(Session session, String action) throws Exception {
        String url = AUDIT + "?size=200" + (action == null ? "" : "&action=" + action);
        return JsonPath.read(fetch(session, url), "$.content");
    }

    private String fetch(Session session, String url) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, session.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    private static Map<String, Object> single(List<Map<String, Object>> entries, String action) {
        List<Map<String, Object>> matching = entries.stream().filter(e -> action.equals(e.get("action"))).toList();
        assertThat(matching).as(action + " entries").hasSize(1);
        return matching.get(0);
    }
}
