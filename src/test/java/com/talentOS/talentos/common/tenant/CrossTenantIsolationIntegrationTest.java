package com.talentOS.talentos.common.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import com.talentOS.talentos.support.TestFiles;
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
    private String globexJobId;
    private String globexTemplateId;
    private String globexCandidateId;
    private String globexResumeId;
    private String globexOpenJobId;
    private String globexApplicationId;
    private String acmeCandidateId;
    private String acmeOpenJobId;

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
        globexJobId = JsonPath.read(postJson(globexAdmin, "/api/v1/jobs", JOB), "$.id");
        globexTemplateId = JsonPath.read(postJson(globexAdmin, "/api/v1/job-templates",
                "{\"name\": \"Globex template\", \"job\": " + JOB + "}"), "$.id");
        postJson(acmeAdmin, "/api/v1/jobs", JOB); // so Acme's lists are not trivially empty
        postJson(acmeAdmin, "/api/v1/job-templates", "{\"name\": \"Acme template\", \"job\": " + JOB + "}");

        globexCandidateId = JsonPath.read(postJson(globexAdmin, "/api/v1/candidates", CANDIDATE), "$.id");
        globexResumeId = JsonPath.read(mockMvc.perform(multipart("/api/v1/candidates/" + globexCandidateId + "/resumes")
                        .file(new MockMultipartFile("file", "cv.pdf", "application/pdf", TestFiles.pdf()))
                        .header(HttpHeaders.AUTHORIZATION, globexAdmin.bearer()))
                .andReturn().getResponse().getContentAsString(), "$.id");
        // Acme has a candidate with the SAME email: allowed (unique per organization), and must not collide.
        acmeCandidateId = JsonPath.read(postJson(acmeAdmin, "/api/v1/candidates", CANDIDATE), "$.id");

        // Applications need PUBLISHED jobs; globexJobId must stay a draft for the hostile-write checks.
        globexOpenJobId = publishedJob(globexAdmin);
        globexApplicationId = JsonPath.read(postJson(globexAdmin, "/api/v1/applications",
                application(globexCandidateId, globexOpenJobId)), "$.application.id");
        acmeOpenJobId = publishedJob(acmeAdmin);
        postJson(acmeAdmin, "/api/v1/applications", application(acmeCandidateId, acmeOpenJobId));
    }

    private String publishedJob(Session admin) throws Exception {
        String jobId = JsonPath.read(postJson(admin, "/api/v1/jobs", JOB), "$.id");
        postJson(admin, "/api/v1/jobs/" + jobId + "/publish", "");
        return jobId;
    }

    private static String application(String candidateId, String jobId) {
        return "{\"candidateId\": \"%s\", \"jobId\": \"%s\"}".formatted(candidateId, jobId);
    }

    private static final String CANDIDATE = """
            {"firstName": "Globex", "lastName": "Secret", "email": "secret.candidate@example.com", "skills": ["Java"]}
            """;


    private static final String JOB = """
            {"title": "Globex secret job", "description": "d", "workplaceType": "ONSITE", "employmentType": "FULL_TIME",
             "requiredSkills": ["Java"]}
            """;

    Stream<Arguments> endpointsTargetingAnotherTenantsResource() {
        String userUpdate = "{\"firstName\": \"Hacked\", \"lastName\": \"X\", \"role\": \"ORG_ADMIN\"}";
        return Stream.of(
                // ---- users ----
                Arguments.of(HttpMethod.GET, "/api/v1/users/" + globexMemberId, null),
                Arguments.of(HttpMethod.PUT, "/api/v1/users/" + globexMemberId, userUpdate),
                Arguments.of(HttpMethod.POST, "/api/v1/users/" + globexMemberId + "/disable", null),
                Arguments.of(HttpMethod.POST, "/api/v1/users/" + globexMemberId + "/enable", null),
                Arguments.of(HttpMethod.GET, "/api/v1/users/" + globexAdminId, null),
                // ---- jobs ----
                Arguments.of(HttpMethod.GET, "/api/v1/jobs/" + globexJobId, null),
                Arguments.of(HttpMethod.PUT, "/api/v1/jobs/" + globexJobId, JOB),
                Arguments.of(HttpMethod.POST, "/api/v1/jobs/" + globexJobId + "/publish", null),
                Arguments.of(HttpMethod.POST, "/api/v1/jobs/" + globexJobId + "/unpublish", null),
                Arguments.of(HttpMethod.POST, "/api/v1/jobs/" + globexJobId + "/close", null),
                Arguments.of(HttpMethod.DELETE, "/api/v1/jobs/" + globexJobId, null),
                // ---- job templates ----
                Arguments.of(HttpMethod.GET, "/api/v1/job-templates/" + globexTemplateId, null),
                Arguments.of(HttpMethod.PUT, "/api/v1/job-templates/" + globexTemplateId,
                        "{\"name\": \"Hijacked\", \"job\": " + JOB + "}"),
                Arguments.of(HttpMethod.POST, "/api/v1/job-templates/" + globexTemplateId + "/jobs", null),
                Arguments.of(HttpMethod.DELETE, "/api/v1/job-templates/" + globexTemplateId, null),
                // ---- candidates and resumes ----
                Arguments.of(HttpMethod.GET, "/api/v1/candidates/" + globexCandidateId, null),
                Arguments.of(HttpMethod.PUT, "/api/v1/candidates/" + globexCandidateId,
                        "{\"firstName\": \"Hacked\", \"lastName\": \"X\", \"email\": \"hacked@example.com\"}"),
                Arguments.of(HttpMethod.DELETE, "/api/v1/candidates/" + globexCandidateId, null),
                Arguments.of(HttpMethod.GET, "/api/v1/candidates/" + globexCandidateId + "/resumes", null),
                Arguments.of(HttpMethod.GET, "/api/v1/candidates/" + globexCandidateId + "/resumes/" + globexResumeId + "/content", null),
                Arguments.of(HttpMethod.DELETE, "/api/v1/candidates/" + globexCandidateId + "/resumes/" + globexResumeId, null),
                // ---- applications: reading, moving, and pointing a new application at Globex's records ----
                Arguments.of(HttpMethod.GET, "/api/v1/applications/" + globexApplicationId, null),
                Arguments.of(HttpMethod.POST, "/api/v1/applications/" + globexApplicationId + "/advance", "{\"stage\": \"SCREENING\"}"),
                Arguments.of(HttpMethod.POST, "/api/v1/applications/" + globexApplicationId + "/reject", null),
                Arguments.of(HttpMethod.POST, "/api/v1/applications/" + globexApplicationId + "/withdraw", null),
                Arguments.of(HttpMethod.GET, "/api/v1/jobs/" + globexOpenJobId + "/pipeline", null),
                Arguments.of(HttpMethod.POST, "/api/v1/applications", application(globexCandidateId, globexOpenJobId)),
                Arguments.of(HttpMethod.POST, "/api/v1/applications", application(acmeCandidateId, globexOpenJobId)),
                Arguments.of(HttpMethod.POST, "/api/v1/applications", application(globexCandidateId, acmeOpenJobId))
                // ---- add interviews... here as that module arrives ----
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

        List<String> jobOrgs = JsonPath.read(list("/api/v1/jobs?size=100"), "$.content[*].organizationId");
        assertThat(jobOrgs).isNotEmpty().containsOnly(acmeOrgId);
        List<String> jobsFoundBySearch = JsonPath.read(list("/api/v1/jobs?q=globex&size=100"), "$.content[*].organizationId");
        assertThat(jobsFoundBySearch).as("search must not reach into Globex").containsOnly(acmeOrgId);

        List<String> templateOrgs = JsonPath.read(list("/api/v1/job-templates?size=100"), "$.content[*].organizationId");
        assertThat(templateOrgs).isNotEmpty().containsOnly(acmeOrgId);

        List<String> candidateOrgs = JsonPath.read(list("/api/v1/candidates?size=100"), "$.content[*].organizationId");
        assertThat(candidateOrgs).isNotEmpty().containsOnly(acmeOrgId);
        List<String> candidatesByEmail = JsonPath.read(list("/api/v1/candidates?q=secret.candidate&size=100"), "$.content[*].id");
        assertThat(candidatesByEmail).hasSize(1).doesNotContain(globexCandidateId);

        List<String> applicationOrgs = JsonPath.read(list("/api/v1/applications?size=100"), "$.content[*].organizationId");
        assertThat(applicationOrgs).isNotEmpty().containsOnly(acmeOrgId);
        List<String> applicationsForGlobexJob = JsonPath.read(list("/api/v1/applications?jobId=" + globexOpenJobId), "$.content");
        assertThat(applicationsForGlobexJob).as("a foreign id in a filter finds nothing").isEmpty();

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

        mockMvc.perform(post("/api/v1/jobs/" + globexJobId + "/close").header(HttpHeaders.AUTHORIZATION, acmeAdmin.bearer()));
        mockMvc.perform(request(HttpMethod.DELETE, "/api/v1/jobs/" + globexJobId).header(HttpHeaders.AUTHORIZATION, acmeAdmin.bearer()));
        String globexJob = list(globexAdmin, "/api/v1/jobs/" + globexJobId);
        assertThat(JsonPath.<String>read(globexJob, "$.status")).isEqualTo("DRAFT");
        assertThat(JsonPath.<String>read(globexJob, "$.title")).isEqualTo("Globex secret job");

        mockMvc.perform(multipart("/api/v1/candidates/" + globexCandidateId + "/resumes")
                .file(new MockMultipartFile("file", "x.pdf", "application/pdf", TestFiles.pdf()))
                .header(HttpHeaders.AUTHORIZATION, acmeAdmin.bearer()))
                .andExpect(result -> assertThat(result.getResponse().getStatus()).isEqualTo(404));
        String globexResumes = list(globexAdmin, "/api/v1/candidates/" + globexCandidateId + "/resumes");
        assertThat(JsonPath.<List<String>>read(globexResumes, "$[*].id")).containsExactly(globexResumeId);
        assertThat(JsonPath.<String>read(list(globexAdmin, "/api/v1/candidates/" + globexCandidateId), "$.firstName"))
                .isEqualTo("Globex");

        mockMvc.perform(post("/api/v1/applications/" + globexApplicationId + "/reject").header(HttpHeaders.AUTHORIZATION, acmeAdmin.bearer()));
        String globexApplication = list(globexAdmin, "/api/v1/applications/" + globexApplicationId);
        assertThat(JsonPath.<String>read(globexApplication, "$.application.stage")).isEqualTo("APPLIED");
        assertThat(JsonPath.<List<Object>>read(globexApplication, "$.history")).hasSize(1);
    }

    private String postJson(Session session, String url, String json) throws Exception {
        return mockMvc.perform(post(url).header(HttpHeaders.AUTHORIZATION, session.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(json))
                .andReturn().getResponse().getContentAsString();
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
