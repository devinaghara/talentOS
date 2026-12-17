package com.talentOS.talentos.application;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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

/** The pipeline end to end, including the cross-module rules (job closing, candidate erasure, job deletion). */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApplicationApiIntegrationTest {

    private static final String APPLICATIONS = "/api/v1/applications";

    @Autowired
    private MockMvc mockMvc;

    private Session admin;
    private String adminId;
    private String jobId;
    private String riya;
    private String arjun;

    @BeforeEach
    void setUp() throws Exception {
        AuthTestClient auth = new AuthTestClient(mockMvc);
        String id = AuthTestClient.unique();
        admin = auth.register("Pipeline " + id, "admin-" + id + "@pipeline.com");
        adminId = JsonPath.read(body(send(get("/api/v1/auth/me"))), "$.id");
        jobId = publishedJob("Backend Engineer");
        riya = candidate("Riya", "riya@example.com");
        arjun = candidate("Arjun", "arjun@example.com");
    }

    @Test
    void applyingStartsInAppliedWithAFirstHistoryEntry() throws Exception {
        send(post(APPLICATIONS), apply(riya, jobId, "Referred by Arjun"))
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, matchesPattern(".*/api/v1/applications/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.application.stage").value("APPLIED"))
                .andExpect(jsonPath("$.application.active").value(true))
                .andExpect(jsonPath("$.application.candidateName").value("Riya Test"))
                .andExpect(jsonPath("$.application.jobTitle").value("Backend Engineer"))
                .andExpect(jsonPath("$.history", hasSize(1)))
                .andExpect(jsonPath("$.history[0].fromStage").value(nullValue()))
                .andExpect(jsonPath("$.history[0].toStage").value("APPLIED"))
                .andExpect(jsonPath("$.history[0].reason").value("Referred by Arjun"))
                .andExpect(jsonPath("$.history[0].changedByUserId").value(adminId));
    }

    @Test
    void onlyPublishedJobsAcceptApplications() throws Exception {
        String draft = createJob("Draft job");
        send(post(APPLICATIONS), apply(riya, draft, null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("Applications are only accepted for published jobs (this job is DRAFT)"));

        send(post(APPLICATIONS), apply(riya, "00000000-0000-7000-8000-000000000000", null)).andExpect(status().isNotFound());
    }

    @Test
    void oneApplicationPerCandidateAndJobUnlessWithdrawn() throws Exception {
        String first = createApplication(riya, jobId);
        send(post(APPLICATIONS), apply(riya, jobId, null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This candidate already has an application for this job (APPLIED)"));

        // Withdrawn → may apply again.
        send(post(APPLICATIONS + "/" + first + "/withdraw"), "{\"reason\": \"Accepted another offer\"}").andExpect(status().isOk());
        String second = createApplication(riya, jobId);

        // Rejected → never again for this job.
        send(post(APPLICATIONS + "/" + second + "/reject")).andExpect(status().isOk());
        send(post(APPLICATIONS), apply(riya, jobId, null))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("This candidate was rejected for this job and cannot apply to it again"));

        // ...but other jobs are fine.
        createApplication(riya, publishedJob("Platform Engineer"));
    }

    @Test
    void walkThePipelineToHired() throws Exception {
        String application = createApplication(riya, jobId);
        for (String stage : new String[] {"SCREENING", "SHORTLISTED", "INTERVIEW", "OFFER", "HIRED"}) {
            send(post(APPLICATIONS + "/" + application + "/advance"), "{\"stage\": \"" + stage + "\", \"note\": \"ok\"}")
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.application.stage").value(stage));
        }

        send(get(APPLICATIONS + "/" + application))
                .andExpect(jsonPath("$.application.active").value(false))
                .andExpect(jsonPath("$.history[*].toStage", contains(
                        "APPLIED", "SCREENING", "SHORTLISTED", "INTERVIEW", "OFFER", "HIRED")));
        send(post(APPLICATIONS + "/" + application + "/reject"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("This application is HIRED; it can no longer change"));
    }

    @Test
    void skippingAndStaleClicksAreRefused() throws Exception {
        String application = createApplication(riya, jobId);

        send(post(APPLICATIONS + "/" + application + "/advance"), "{\"stage\": \"OFFER\"}")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("This application is in APPLIED; it can only advance to SCREENING"));
        send(post(APPLICATIONS + "/" + application + "/advance"), "{\"stage\": \"SCREENING\"}").andExpect(status().isOk());
        send(post(APPLICATIONS + "/" + application + "/advance"), "{\"stage\": \"SCREENING\"}") // the double click
                .andExpect(status().isUnprocessableContent());
        send(post(APPLICATIONS + "/" + application + "/advance"), "{}").andExpect(status().isBadRequest());

        send(get(APPLICATIONS + "/" + application)).andExpect(jsonPath("$.history", hasSize(2)));
    }

    @Test
    void closingAJobRejectsItsOpenApplications() throws Exception {
        String open = createApplication(riya, jobId);
        String hired = createApplication(arjun, jobId);
        for (String stage : new String[] {"SCREENING", "SHORTLISTED", "INTERVIEW", "OFFER", "HIRED"}) {
            send(post(APPLICATIONS + "/" + hired + "/advance"), "{\"stage\": \"" + stage + "\"}").andExpect(status().isOk());
        }

        send(post("/api/v1/jobs/" + jobId + "/close")).andExpect(status().isOk());

        send(get(APPLICATIONS + "/" + open))
                .andExpect(jsonPath("$.application.stage").value("REJECTED"))
                .andExpect(jsonPath("$.history[1].reason").value("Job closed"))
                .andExpect(jsonPath("$.history[1].changedByUserId").value(adminId));
        send(get(APPLICATIONS + "/" + hired)).andExpect(jsonPath("$.application.stage").value("HIRED")); // finished ones stay
        send(get("/api/v1/jobs/" + jobId + "/pipeline"))
                .andExpect(jsonPath("$.stages.REJECTED").value(1))
                .andExpect(jsonPath("$.stages.HIRED").value(1))
                .andExpect(jsonPath("$.active").value(0));
        send(post(APPLICATIONS), apply(candidate("Late", "late@example.com"), jobId, null))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void deletingACandidateErasesTheirApplications() throws Exception {
        String application = createApplication(riya, jobId);
        send(post(APPLICATIONS + "/" + application + "/advance"), "{\"stage\": \"SCREENING\"}").andExpect(status().isOk());

        send(delete("/api/v1/candidates/" + riya)).andExpect(status().isNoContent());

        send(get(APPLICATIONS + "/" + application)).andExpect(status().isNotFound());
        send(get("/api/v1/jobs/" + jobId + "/pipeline")).andExpect(jsonPath("$.total").value(0));
    }

    @Test
    void aJobWithApplicationsCannotBeDeletedEvenAsADraft() throws Exception {
        createApplication(riya, jobId);
        send(post("/api/v1/jobs/" + jobId + "/unpublish")).andExpect(status().isOk());

        send(delete("/api/v1/jobs/" + jobId))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("This job has applications; close it instead of deleting it"));
        send(get("/api/v1/jobs/" + jobId)).andExpect(status().isOk());
    }

    @Test
    void pipelineCountsListEveryStage() throws Exception {
        createApplication(riya, jobId);
        String screened = createApplication(arjun, jobId);
        send(post(APPLICATIONS + "/" + screened + "/advance"), "{\"stage\": \"SCREENING\"}").andExpect(status().isOk());

        send(get("/api/v1/jobs/" + jobId + "/pipeline"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.stages.APPLIED").value(1))
                .andExpect(jsonPath("$.stages.SCREENING").value(1))
                .andExpect(jsonPath("$.stages.OFFER").value(0))
                .andExpect(jsonPath("$.active").value(2))
                .andExpect(jsonPath("$.total").value(2));
        send(get("/api/v1/jobs/00000000-0000-7000-8000-000000000000/pipeline")).andExpect(status().isNotFound());
    }

    @Test
    void searchFilters() throws Exception {
        String otherJob = publishedJob("Data Engineer");
        String a1 = createApplication(riya, jobId);
        String a2 = createApplication(arjun, jobId);
        String a3 = createApplication(riya, otherJob);
        send(post(APPLICATIONS + "/" + a2 + "/reject")).andExpect(status().isOk());

        expectIds(get(APPLICATIONS).param("jobId", jobId), a1, a2);
        expectIds(get(APPLICATIONS).param("candidateId", riya), a1, a3);
        expectIds(get(APPLICATIONS).param("jobId", jobId).param("active", "true"), a1);
        expectIds(get(APPLICATIONS).param("active", "false"), a2);
        expectIds(get(APPLICATIONS).param("stage", "APPLIED").param("candidateId", riya), a1, a3);
        send(get(APPLICATIONS).param("sort", "candidate")).andExpect(status().isBadRequest());
    }

    // ---- helpers --------------------------------------------------------------------------------

    private void expectIds(MockHttpServletRequestBuilder request, String... ids) throws Exception {
        send(request.param("size", "50")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", containsInAnyOrder((Object[]) ids)));
    }

    private String createApplication(String candidateId, String job) throws Exception {
        return JsonPath.read(body(send(post(APPLICATIONS), apply(candidateId, job, null)).andExpect(status().isCreated())),
                "$.application.id");
    }

    private static String apply(String candidateId, String job, String note) {
        return note == null
                ? "{\"candidateId\": \"%s\", \"jobId\": \"%s\"}".formatted(candidateId, job)
                : "{\"candidateId\": \"%s\", \"jobId\": \"%s\", \"note\": \"%s\"}".formatted(candidateId, job, note);
    }

    private String publishedJob(String title) throws Exception {
        String id = createJob(title);
        send(post("/api/v1/jobs/" + id + "/publish")).andExpect(status().isOk());
        return id;
    }

    private String createJob(String title) throws Exception {
        return JsonPath.read(body(send(post("/api/v1/jobs"), """
                {"title": "%s", "description": "d", "workplaceType": "REMOTE", "employmentType": "FULL_TIME",
                 "requiredSkills": ["Java"]}
                """.formatted(title)).andExpect(status().isCreated())), "$.id");
    }

    private String candidate(String firstName, String email) throws Exception {
        return JsonPath.read(body(send(post("/api/v1/candidates"),
                "{\"firstName\": \"%s\", \"lastName\": \"Test\", \"email\": \"%s\"}".formatted(firstName, email))
                .andExpect(status().isCreated())), "$.id");
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private ResultActions send(MockHttpServletRequestBuilder request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, admin.bearer()));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
