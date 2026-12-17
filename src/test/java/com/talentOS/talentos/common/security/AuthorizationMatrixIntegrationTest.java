package com.talentOS.talentos.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeAll;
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

import com.talentOS.talentos.auth.service.AccessTokenService;
import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.user.entity.UserRole;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * Every role × every protected endpoint, with REAL users and tokens.
 *
 * <p>The required permission of each endpoint is written down here independently of the controller
 * annotations, so this test catches a wrong annotation (e.g. USER_VIEW where USER_MANAGE was meant).
 * Expected outcome = "does this role's permission set contain the required permission?".
 *
 * <p>Allowed calls may legitimately return 200/201/204/404/409/422 depending on data state, so we assert
 * only "not 401/403". Denied calls must be exactly 403 FORBIDDEN.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS) // one expensive setup (BCrypt logins) for all cases
class AuthorizationMatrixIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessTokenService accessTokenService;

    private final Map<UserRole, String> tokens = new EnumMap<>(UserRole.class);
    private String superAdminToken;
    private String targetUserId;
    private String targetJobId;
    private String targetTemplateId;

    @BeforeAll
    void createOneUserPerRole() throws Exception {
        AuthTestClient auth = new AuthTestClient(mockMvc);
        String id = AuthTestClient.unique();
        String adminToken = auth.register("Matrix " + id, "admin-" + id + "@matrix.com").accessToken();
        tokens.put(UserRole.ORG_ADMIN, adminToken);

        for (UserRole role : UserRole.values()) {
            if (role == UserRole.ORG_ADMIN) {
                continue;
            }
            String email = role.name().toLowerCase() + "-" + id + "@matrix.com";
            createUser(adminToken, email, role);
            auth.verifyEmail(email); // members must verify before their first login
            tokens.put(role, auth.login(email, AuthTestClient.PASSWORD).accessToken());
        }
        targetUserId = JsonPath.read(createUser(adminToken, "target-" + id + "@matrix.com", UserRole.RECRUITER), "$.id");
        targetJobId = JsonPath.read(post(adminToken, "/api/v1/jobs", JOB), "$.id");
        targetTemplateId = JsonPath.read(post(adminToken, "/api/v1/job-templates", template()), "$.id");
        superAdminToken = accessTokenService.issue(UUID.randomUUID(), null, PlatformRole.SUPER_ADMIN.name()).value();
    }

    /** One case per (role, endpoint): role name, the endpoint, and that role's permission set. */
    Stream<Arguments> cases() {
        Stream<Endpoint> endpoints = Stream.of(
                new Endpoint(HttpMethod.GET, "/api/v1/users", () -> null, Permission.USER_VIEW),
                new Endpoint(HttpMethod.GET, "/api/v1/users/{target}", () -> null, Permission.USER_VIEW),
                new Endpoint(HttpMethod.POST, "/api/v1/users", () -> """
                        {"email": "new-%s@matrix.com", "firstName": "N", "lastName": "U",
                         "role": "INTERVIEWER", "password": "%s"}
                        """.formatted(AuthTestClient.unique(), AuthTestClient.PASSWORD), Permission.USER_MANAGE),
                new Endpoint(HttpMethod.PUT, "/api/v1/users/{target}",
                        () -> "{\"firstName\": \"T\", \"lastName\": \"U\", \"role\": \"RECRUITER\"}", Permission.USER_MANAGE),
                new Endpoint(HttpMethod.POST, "/api/v1/users/{target}/disable", () -> null, Permission.USER_MANAGE),
                new Endpoint(HttpMethod.POST, "/api/v1/users/{target}/enable", () -> null, Permission.USER_MANAGE),
                new Endpoint(HttpMethod.GET, "/api/v1/organizations/current", () -> null, Permission.ORGANIZATION_VIEW),
                new Endpoint(HttpMethod.PUT, "/api/v1/organizations/current",
                        () -> "{\"name\": \"Matrix Renamed\"}", Permission.ORGANIZATION_MANAGE),
                new Endpoint(HttpMethod.GET, "/api/v1/audit-logs", () -> null, Permission.AUDIT_LOG_VIEW),
                new Endpoint(HttpMethod.GET, "/api/v1/organizations", () -> null, Permission.PLATFORM_ORGANIZATION_MANAGE),
                new Endpoint(HttpMethod.POST, "/api/v1/organizations",
                        () -> "{\"name\": \"Platform " + AuthTestClient.unique() + "\"}", Permission.PLATFORM_ORGANIZATION_MANAGE),
                // ---- jobs ----
                new Endpoint(HttpMethod.GET, "/api/v1/jobs", () -> null, Permission.JOB_VIEW),
                new Endpoint(HttpMethod.GET, "/api/v1/jobs/{job}", () -> null, Permission.JOB_VIEW),
                new Endpoint(HttpMethod.POST, "/api/v1/jobs", () -> JOB, Permission.JOB_MANAGE),
                new Endpoint(HttpMethod.PUT, "/api/v1/jobs/{job}", () -> JOB, Permission.JOB_MANAGE),
                new Endpoint(HttpMethod.POST, "/api/v1/jobs/{job}/publish", () -> null, Permission.JOB_MANAGE),
                new Endpoint(HttpMethod.POST, "/api/v1/jobs/{job}/unpublish", () -> null, Permission.JOB_MANAGE),
                new Endpoint(HttpMethod.POST, "/api/v1/jobs/{job}/close", () -> null, Permission.JOB_MANAGE),
                new Endpoint(HttpMethod.DELETE, "/api/v1/jobs/{job}", () -> null, Permission.JOB_MANAGE),
                // ---- job templates ----
                new Endpoint(HttpMethod.GET, "/api/v1/job-templates", () -> null, Permission.JOB_VIEW),
                new Endpoint(HttpMethod.GET, "/api/v1/job-templates/{template}", () -> null, Permission.JOB_VIEW),
                new Endpoint(HttpMethod.POST, "/api/v1/job-templates", AuthorizationMatrixIntegrationTest::template, Permission.JOB_MANAGE),
                new Endpoint(HttpMethod.PUT, "/api/v1/job-templates/{template}", AuthorizationMatrixIntegrationTest::template, Permission.JOB_MANAGE),
                new Endpoint(HttpMethod.POST, "/api/v1/job-templates/{template}/jobs", () -> null, Permission.JOB_MANAGE),
                new Endpoint(HttpMethod.DELETE, "/api/v1/job-templates/{template}", () -> null, Permission.JOB_MANAGE));

        return endpoints.flatMap(endpoint -> Stream.concat(
                Arrays.stream(UserRole.values()).map(role -> Arguments.of(role.name(), endpoint, role.permissions())),
                Stream.of(Arguments.of(PlatformRole.SUPER_ADMIN.name(), endpoint, PlatformRole.SUPER_ADMIN.permissions()))));
    }

    @ParameterizedTest(name = "{0} → {1}")
    @MethodSource("cases")
    void roleCanCallEndpointIffItHoldsTheRequiredPermission(String role, Endpoint endpoint,
                                                            Set<Permission> rolePermissions) throws Exception {
        String token = role.equals(PlatformRole.SUPER_ADMIN.name()) ? superAdminToken : tokens.get(UserRole.valueOf(role));
        boolean shouldBeAllowed = rolePermissions.contains(endpoint.required());

        MockHttpServletResponse response = mockMvc.perform(endpoint.toRequest(targetUserId, targetJobId, targetTemplateId)
                        .header(HttpHeaders.AUTHORIZATION, AuthTestClient.bearer(token)))
                .andReturn().getResponse();

        if (shouldBeAllowed) {
            assertThat(response.getStatus()).as("%s should be allowed (got body %s)", role, response.getContentAsString())
                    .isNotIn(401, 403);
        } else {
            assertThat(response.getStatus()).as("%s should be forbidden", role).isEqualTo(403);
            assertThat(JsonPath.<String>read(response.getContentAsString(), "$.code")).isEqualTo("FORBIDDEN");
        }
    }

    private String createUser(String adminToken, String email, UserRole role) throws Exception {
        return mockMvc.perform(request(HttpMethod.POST, "/api/v1/users")
                        .header(HttpHeaders.AUTHORIZATION, AuthTestClient.bearer(adminToken))
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "%s", "firstName": "M", "lastName": "U", "role": "%s", "password": "%s"}
                                """.formatted(email, role.name(), AuthTestClient.PASSWORD)))
                .andReturn().getResponse().getContentAsString();
    }

    private static final String JOB = """
            {"title": "Matrix job", "description": "d", "workplaceType": "ONSITE", "employmentType": "FULL_TIME",
             "requiredSkills": ["Java"]}
            """;

    /** Unique name per call: template names are unique per organization. */
    private static String template() {
        return "{\"name\": \"Template " + AuthTestClient.unique() + "\", \"job\": " + JOB + "}";
    }

    private String post(String token, String path, String json) throws Exception {
        return mockMvc.perform(request(HttpMethod.POST, path).header(HttpHeaders.AUTHORIZATION, AuthTestClient.bearer(token))
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse().getContentAsString();
    }

    record Endpoint(HttpMethod method, String path, Supplier<String> body, Permission required) {

        MockHttpServletRequestBuilder toRequest(String targetUserId, String targetJobId, String targetTemplateId) {
            MockHttpServletRequestBuilder builder = request(method, path.replace("{target}", targetUserId)
                    .replace("{job}", targetJobId).replace("{template}", targetTemplateId));
            String json = body.get(); // fresh body per call (unique emails/names)
            return json == null ? builder : builder.contentType(MediaType.APPLICATION_JSON).content(json);
        }

        @Override
        public String toString() {
            return method + " " + path + " [needs " + required + "]";
        }
    }
}
