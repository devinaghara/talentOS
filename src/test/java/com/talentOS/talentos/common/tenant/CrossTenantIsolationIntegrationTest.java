package com.talentOS.talentos.common.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.List;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * THE tenant-isolation suite: Acme's ORG_ADMIN (who holds every tenant permission) aims every
 * tenant-scoped endpoint at Globex's data.
 *
 * <ul>
 *   <li>By id: must be 404, exactly like a non-existent id. Never 200, and never 403 either:
 *       a 403 would confirm that the id exists in some other organization.</li>
 *   <li>Lists: must contain only Acme's rows.</li>
 * </ul>
 * Every new tenant-owned module (jobs, candidates, applications...) adds its endpoints here.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CrossTenantIsolationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    private Session acmeAdmin;
    private Session globexAdmin;
    private String acmeOrgId;
    private String globexOrgId;
    private String globexAdminId;
    private String globexMemberId;

    @BeforeAll
    void createTwoTenants() throws Exception {
        AuthTestClient auth = new AuthTestClient(mockMvc);
        String id = AuthTestClient.unique();
        acmeAdmin = auth.register("Acme " + id, "admin-" + id + "@acme.com");
        globexAdmin = auth.register("Globex " + id, "admin-" + id + "@globex.com");

        acmeOrgId = JsonPath.read(me(acmeAdmin), "$.organization.id");
        globexOrgId = JsonPath.read(me(globexAdmin), "$.organization.id");
        globexAdminId = JsonPath.read(me(globexAdmin), "$.id");
        globexMemberId = JsonPath.read(mockMvc.perform(post("/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, globexAdmin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "member-%s@globex.com", "firstName": "G", "lastName": "M",
                                 "role": "RECRUITER", "password": "%s"}
                                """.formatted(id, AuthTestClient.PASSWORD)))
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    Stream<Arguments> endpointsTargetingAnotherTenantsResource() {
        String userUpdate = "{\"firstName\": \"Hacked\", \"lastName\": \"X\", \"role\": \"ORG_ADMIN\"}";
        return Stream.of(
                // ---- users ----
                Arguments.of(HttpMethod.GET, "/api/v1/users/" + globexMemberId, null),
                Arguments.of(HttpMethod.PUT, "/api/v1/users/" + globexMemberId, userUpdate),
                Arguments.of(HttpMethod.POST, "/api/v1/users/" + globexMemberId + "/disable", null),
                Arguments.of(HttpMethod.POST, "/api/v1/users/" + globexMemberId + "/enable", null),
                Arguments.of(HttpMethod.GET, "/api/v1/users/" + globexAdminId, null)
                // ---- add jobs, candidates, applications... here as those modules arrive ----
        );
    }

    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("endpointsTargetingAnotherTenantsResource")
    void anotherTenantsResourceLooksLikeItDoesNotExist(HttpMethod method, String path, String body) throws Exception {
        MockHttpServletRequestBuilder request = request(method, path).header(HttpHeaders.AUTHORIZATION, acmeAdmin.bearer());
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        MockHttpServletResponse response = mockMvc.perform(request).andReturn().getResponse();

        assertThat(response.getStatus()).as("must not reveal or touch Globex's resource").isEqualTo(404);
        assertThat(JsonPath.<String>read(response.getContentAsString(), "$.code")).isEqualTo("RESOURCE_NOT_FOUND");
    }

    @Test
    void listsContainOnlyTheCallersTenant() throws Exception {
        List<String> userOrgs = JsonPath.read(list("/api/v1/users?size=100"), "$.content[*].organizationId");
        assertThat(userOrgs).isNotEmpty().containsOnly(acmeOrgId);

        List<String> auditTargets = JsonPath.read(list("/api/v1/audit-logs?size=200"), "$.content[*].targetId");
        assertThat(auditTargets).doesNotContain(globexOrgId, globexAdminId, globexMemberId);

        String currentOrg = JsonPath.read(list("/api/v1/organizations/current"), "$.id");
        assertThat(currentOrg).isEqualTo(acmeOrgId);
    }

    @Test
    void hostileWritesLeaveTheOtherTenantsDataUntouched() throws Exception {
        mockMvc.perform(request(HttpMethod.PUT, "/api/v1/users/" + globexMemberId)
                .header(HttpHeaders.AUTHORIZATION, acmeAdmin.bearer()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"firstName\": \"Hacked\", \"lastName\": \"X\", \"role\": \"ORG_ADMIN\"}"));
        mockMvc.perform(post("/api/v1/users/" + globexMemberId + "/disable").header(HttpHeaders.AUTHORIZATION, acmeAdmin.bearer()));

        // Ground truth, seen by Globex itself: name, role and status are unchanged.
        String globexView = list(globexAdmin, "/api/v1/users/" + globexMemberId);
        assertThat(JsonPath.<String>read(globexView, "$.firstName")).isEqualTo("G");
        assertThat(JsonPath.<String>read(globexView, "$.role")).isEqualTo("RECRUITER");
        assertThat(JsonPath.<String>read(globexView, "$.status")).isEqualTo("ACTIVE");
    }

    private String me(Session session) throws Exception {
        return list(session, "/api/v1/auth/me");
    }

    private String list(String url) throws Exception {
        return list(acmeAdmin, url);
    }

    private String list(Session session, String url) throws Exception {
        return mockMvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, session.bearer()))
                .andReturn().getResponse().getContentAsString();
    }
}
