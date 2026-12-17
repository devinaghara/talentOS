package com.talentOS.talentos.job;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.notNullValue;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/** Jobs and job templates end to end: HTTP → security → service → entity rules → PostgreSQL. */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class JobApiIntegrationTest {

    private static final String JOBS = "/api/v1/jobs";
    private static final String TEMPLATES = "/api/v1/job-templates";

    @Autowired
    private MockMvc mockMvc;

    private Session admin;
    private String adminId;

    @BeforeEach
    void setUp() throws Exception {
        AuthTestClient auth = new AuthTestClient(mockMvc);
        String id = AuthTestClient.unique();
        admin = auth.register("Jobs " + id, "admin-" + id + "@jobs.com"); // a fresh tenant: searches see only this test's jobs
        adminId = JsonPath.read(send(get("/api/v1/auth/me")).andReturn().getResponse().getContentAsString(), "$.id");
    }

    // ---- create / read / update ---------------------------------------------------------------

    @Test
    void createdJobIsANormalizedDraft() throws Exception {
        send(post(JOBS), """
                {"title": "  Senior Backend Engineer ", "description": "Build the platform", "department": "Engineering",
                 "location": "Pune", "workplaceType": "HYBRID", "employmentType": "FULL_TIME",
                 "minExperienceYears": 4, "maxExperienceYears": 8,
                 "requiredSkills": ["Java", " Spring   Boot ", "java"], "preferredSkills": ["Kubernetes"]}
                """)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, matchesPattern(".*/api/v1/jobs/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.title").value("Senior Backend Engineer"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.requiredSkills", contains("Java", "Spring Boot")))
                .andExpect(jsonPath("$.preferredSkills", contains("Kubernetes")))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()))
                .andExpect(jsonPath("$.createdByUserId").value(adminId));
    }

    @Test
    void shapeErrorsAre400WithFieldDetails() throws Exception {
        send(post(JOBS), """
                {"title": "", "workplaceType": "ONSITE", "minExperienceYears": -1, "requiredSkills": [" "]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder(
                        "title", "employmentType", "minExperienceYears", "requiredSkills[0]")));
    }

    @Test
    void unknownEnumValueIs400() throws Exception {
        send(post(JOBS), job("X", "ONSITE", "PERMANENT", "[]")).andExpect(status().isBadRequest());
    }

    @Test
    void crossFieldRulesAre422() throws Exception {
        send(post(JOBS), """
                {"title": "T", "workplaceType": "REMOTE", "employmentType": "CONTRACT",
                 "minExperienceYears": 9, "maxExperienceYears": 2}
                """)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code").value("BUSINESS_RULE_VIOLATION"));

        send(post(JOBS), """
                {"title": "T", "workplaceType": "REMOTE", "employmentType": "CONTRACT",
                 "requiredSkills": ["Go"], "preferredSkills": ["go"]}
                """)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("'go' cannot be both a required and a preferred skill"));
    }

    @Test
    void putReplacesTheWholeContent() throws Exception {
        String jobId = createJob(job("Old title", "ONSITE", "FULL_TIME", "[\"Java\"]"));

        send(put(JOBS + "/" + jobId), """
                {"title": "New title", "workplaceType": "REMOTE", "employmentType": "CONTRACT", "requiredSkills": ["Go"]}
                """)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("New title"))
                .andExpect(jsonPath("$.description").value(nullValue())) // left out = cleared
                .andExpect(jsonPath("$.requiredSkills", contains("Go")))
                .andExpect(jsonPath("$.status").value("DRAFT"));

        send(get(JOBS + "/" + jobId)).andExpect(jsonPath("$.requiredSkills", contains("Go")));
    }

    // ---- lifecycle ------------------------------------------------------------------------------

    @Test
    void fullLifecycle() throws Exception {
        String jobId = createJob(job("Engineer", "ONSITE", "FULL_TIME", "[\"Java\"]"));

        send(post(JOBS + "/" + jobId + "/publish"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED"))
                .andExpect(jsonPath("$.publishedAt").value(notNullValue()));
        send(put(JOBS + "/" + jobId), job("Engineer II", "ONSITE", "FULL_TIME", "[\"Java\"]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PUBLISHED")); // editing never changes the status
        send(post(JOBS + "/" + jobId + "/unpublish"))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.publishedAt").value(nullValue()));
        send(post(JOBS + "/" + jobId + "/publish")).andExpect(status().isOk());
        send(post(JOBS + "/" + jobId + "/close"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.closedAt").value(notNullValue()));
    }

    @Test
    void invalidTransitionsAre422AndChangeNothing() throws Exception {
        String jobId = createJob(job("Engineer", "ONSITE", "FULL_TIME", "[\"Java\"]"));

        send(post(JOBS + "/" + jobId + "/unpublish"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("A DRAFT job cannot become DRAFT"));

        send(post(JOBS + "/" + jobId + "/close")).andExpect(status().isOk());
        send(post(JOBS + "/" + jobId + "/publish"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("A CLOSED job cannot become PUBLISHED"));
        send(put(JOBS + "/" + jobId), job("Reopened?", "ONSITE", "FULL_TIME", "[\"Java\"]"))
                .andExpect(status().isUnprocessableContent());

        send(get(JOBS + "/" + jobId))
                .andExpect(jsonPath("$.status").value("CLOSED"))
                .andExpect(jsonPath("$.title").value("Engineer"));
    }

    @Test
    void incompleteDraftCannotBePublished() throws Exception {
        String jobId = createJob("""
                {"title": "Half-written", "workplaceType": "ONSITE", "employmentType": "FULL_TIME"}
                """);

        send(post(JOBS + "/" + jobId + "/publish"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value(
                        "A job needs a description and at least one required skill before it can be published"));
    }

    @Test
    void onlyDraftsCanBeDeleted() throws Exception {
        String draft = createJob(job("Draft", "ONSITE", "FULL_TIME", "[\"Java\"]"));
        send(delete(JOBS + "/" + draft)).andExpect(status().isNoContent());
        send(get(JOBS + "/" + draft)).andExpect(status().isNotFound());

        String live = createJob(job("Live", "ONSITE", "FULL_TIME", "[\"Java\"]"));
        send(post(JOBS + "/" + live + "/publish")).andExpect(status().isOk());
        send(delete(JOBS + "/" + live))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("Only draft jobs can be deleted; close the job instead"));
    }

    // ---- search ---------------------------------------------------------------------------------

    @Test
    void searchCombinesOptionalFilters() throws Exception {
        String backend = createJob("""
                {"title": "Backend Engineer", "description": "APIs at 100% uptime", "department": "Engineering",
                 "location": "Pune, India", "workplaceType": "HYBRID", "employmentType": "FULL_TIME",
                 "requiredSkills": ["Java"], "preferredSkills": ["Kafka"]}
                """);
        String frontend = createJob("""
                {"title": "Frontend Engineer", "description": "Angular", "department": "Engineering",
                 "location": "Remote", "workplaceType": "REMOTE", "employmentType": "CONTRACT",
                 "requiredSkills": ["TypeScript", "Angular"]}
                """);
        String designer = createJob("""
                {"title": "Product Designer", "description": "Figma", "department": "Design",
                 "location": "Pune, India", "workplaceType": "ONSITE", "employmentType": "FULL_TIME",
                 "requiredSkills": ["Figma"]}
                """);
        send(post(JOBS + "/" + backend + "/publish")).andExpect(status().isOk());

        expectIds(params(), backend, frontend, designer);
        expectIds(params("q", "ENGINEER"), backend, frontend);
        expectIds(params("q", "100%"), backend);                      // % is literal text, not a LIKE wildcard
        expectIds(params("q", "_"));                                  // _ is literal too: no job contains "_"
        expectIds(params("status", "PUBLISHED"), backend);
        expectIds(params("location", "pune", "department", "engineering"), backend);
        expectIds(params("skill", "kafka"), backend);                 // preferred skills count, case-insensitive
        expectIds(params("skill", "angular", "workplaceType", "REMOTE"), frontend);
        expectIds(params("employmentType", "FULL_TIME"), backend, designer);
        expectIds(params("q", "' or 1=1 --"));                        // just text: bind parameters, no injection
    }

    @Test
    void searchSortsAndPages() throws Exception {
        createJob(job("Bravo", "ONSITE", "FULL_TIME", "[]"));
        createJob(job("Alpha", "ONSITE", "FULL_TIME", "[]"));
        createJob(job("Charlie", "ONSITE", "FULL_TIME", "[]"));

        send(get(JOBS + "?sort=title,asc&size=2"))
                .andExpect(jsonPath("$.content[*].title", contains("Alpha", "Bravo")))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void badSearchParametersAre400() throws Exception {
        send(get(JOBS + "?sort=createdByUserId")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"));
        send(get(JOBS + "?status=OPEN")).andExpect(status().isBadRequest());
        send(get(JOBS).param("skill", "x".repeat(61))).andExpect(status().isBadRequest());
    }

    // ---- templates ------------------------------------------------------------------------------

    @Test
    void templateCrudAndCreatingAJobFromIt() throws Exception {
        String templateId = JsonPath.read(send(post(TEMPLATES), template("Backend (senior)", "Senior Backend Engineer"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Backend (senior)"))
                .andExpect(jsonPath("$.job.requiredSkills", contains("Java", "PostgreSQL")))
                .andReturn().getResponse().getContentAsString(), "$.id");

        String jobId = JsonPath.read(send(post(TEMPLATES + "/" + templateId + "/jobs"))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, matchesPattern(".*/api/v1/jobs/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.status").value("DRAFT"))
                .andExpect(jsonPath("$.title").value("Senior Backend Engineer"))
                .andExpect(jsonPath("$.requiredSkills", contains("Java", "PostgreSQL")))
                .andReturn().getResponse().getContentAsString(), "$.id");

        // The job is a copy: changing or deleting the template leaves it alone.
        send(put(TEMPLATES + "/" + templateId), template("Backend (senior)", "Renamed title")).andExpect(status().isOk());
        send(delete(TEMPLATES + "/" + templateId)).andExpect(status().isNoContent());
        send(get(JOBS + "/" + jobId)).andExpect(jsonPath("$.title").value("Senior Backend Engineer"));
        send(get(TEMPLATES + "/" + templateId)).andExpect(status().isNotFound());
    }

    @Test
    void templateNamesAreUniquePerOrganizationIgnoringCase() throws Exception {
        send(post(TEMPLATES), template("Data Engineer", "Data Engineer")).andExpect(status().isCreated());
        send(post(TEMPLATES), template("  DATA engineer ", "Another")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"));

        String other = JsonPath.read(send(post(TEMPLATES), template("ML Engineer", "ML"))
                .andReturn().getResponse().getContentAsString(), "$.id");
        send(put(TEMPLATES + "/" + other), template("data engineer", "ML")).andExpect(status().isConflict());
        send(put(TEMPLATES + "/" + other), template("ml engineer", "ML")).andExpect(status().isOk()); // own name: fine

        // Another organization may use the same name.
        AuthTestClient auth = new AuthTestClient(mockMvc);
        String id = AuthTestClient.unique();
        Session otherOrg = auth.register("Other " + id, "admin-" + id + "@other.com");
        mockMvc.perform(post(TEMPLATES).header(HttpHeaders.AUTHORIZATION, otherOrg.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(template("Data Engineer", "Data Engineer")))
                .andExpect(status().isCreated());
    }

    @Test
    void templateContentIsValidatedLikeAJob() throws Exception {
        send(post(TEMPLATES), """
                {"name": "Broken", "job": {"title": "", "workplaceType": "ONSITE", "employmentType": "FULL_TIME"}}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[0].field").value("job.title"));
        send(post(TEMPLATES), "{\"name\": \"No job\"}").andExpect(status().isBadRequest());
    }

    // ---- helpers --------------------------------------------------------------------------------

    private static String[] params(String... keyValues) {
        return keyValues;
    }

    private void expectIds(String[] params, String... ids) throws Exception {
        MockHttpServletRequestBuilder request = get(JOBS).param("size", "50");
        for (int i = 0; i < params.length; i += 2) {
            request.param(params[i], params[i + 1]); // .param() sends the value verbatim: no URL-encoding surprises
        }
        send(request)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", containsInAnyOrder((Object[]) ids)));
    }

    private String createJob(String json) throws Exception {
        return JsonPath.read(send(post(JOBS), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private static String job(String title, String workplaceType, String employmentType, String requiredSkills) {
        return """
                {"title": "%s", "description": "Description", "workplaceType": "%s", "employmentType": "%s",
                 "requiredSkills": %s}
                """.formatted(title, workplaceType, employmentType, requiredSkills);
    }

    private static String template(String name, String title) {
        return """
                {"name": "%s", "job": {"title": "%s", "description": "Own the backend", "workplaceType": "REMOTE",
                 "employmentType": "FULL_TIME", "minExperienceYears": 5, "requiredSkills": ["Java", "PostgreSQL"]}}
                """.formatted(name, title);
    }

    private ResultActions send(MockHttpServletRequestBuilder request)
            throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, admin.bearer()));
    }

    private ResultActions send(MockHttpServletRequestBuilder request,
                               String json) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
