package com.talentOS.talentos.candidate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.stream.Stream;

import com.jayway.jsonpath.JsonPath;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.AbstractMockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.talentOS.talentos.common.storage.StorageProperties;
import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import com.talentOS.talentos.support.TestFiles;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/** Candidates and their resumes end to end, including the files on disk and the audit trail. */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class CandidateApiIntegrationTest {

    private static final String CANDIDATES = "/api/v1/candidates";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private StorageProperties storageProperties;

    private AuthTestClient auth;
    private String id;
    private Session admin;
    private String orgId;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthTestClient(mockMvc);
        id = AuthTestClient.unique();
        admin = auth.register("Talent " + id, "admin-" + id + "@talent.com");
        orgId = JsonPath.read(send(get("/api/v1/auth/me")).andReturn().getResponse().getContentAsString(), "$.organization.id");
    }

    // ---- profiles -------------------------------------------------------------------------------

    @Test
    void createsAFullProfile() throws Exception {
        send(post(CANDIDATES), """
                {"firstName": " Riya ", "lastName": "Sharma", "email": "Riya.Sharma@Example.com", "phone": "+91 98765 43210",
                 "headline": "Backend engineer", "location": "Pune", "yearsOfExperience": 5, "source": "REFERRAL",
                 "skills": ["Java", "java", "Spring Boot"],
                 "experience": [{"title": "Engineer", "company": "Globex", "startDate": "2021-04-01"}],
                 "education": [{"institution": "COEP", "degree": "B.Tech", "startYear": 2015, "endYear": 2019}],
                 "links": [{"type": "GITHUB", "url": "https://github.com/riya"}]}
                """)
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, matchesPattern(".*/api/v1/candidates/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.firstName").value("Riya"))
                .andExpect(jsonPath("$.email").value("riya.sharma@example.com"))
                .andExpect(jsonPath("$.skills", contains("Java", "Spring Boot")))
                .andExpect(jsonPath("$.experience[0].endDate").doesNotExist())
                .andExpect(jsonPath("$.education[0].degree").value("B.Tech"))
                .andExpect(jsonPath("$.links[0].url").value("https://github.com/riya"))
                .andExpect(jsonPath("$.organizationId").value(orgId));
    }

    @Test
    void emailIsUniquePerOrganizationIgnoringCase() throws Exception {
        createCandidate("Riya", "dup@example.com");
        send(post(CANDIDATES), candidate("Other", "DUP@example.com")).andExpect(status().isConflict());

        String second = createCandidate("Asha", "asha@example.com");
        send(put(CANDIDATES + "/" + second), candidate("Asha", "dup@example.com")).andExpect(status().isConflict());
        send(put(CANDIDATES + "/" + second), candidate("Asha B", "ASHA@example.com")).andExpect(status().isOk());

        Session otherOrg = auth.register("Other " + id, "admin-" + id + "@other.com");
        mockMvc.perform(post(CANDIDATES).header(HttpHeaders.AUTHORIZATION, otherOrg.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content(candidate("Riya", "dup@example.com")))
                .andExpect(status().isCreated());
    }

    @Test
    void validationAndBusinessRules() throws Exception {
        send(post(CANDIDATES), """
                {"firstName": "", "lastName": "X", "email": "not-an-email", "yearsOfExperience": 61,
                 "links": [{"type": "WEBSITE", "url": "javascript:alert(1)"}],
                 "education": [{"institution": "X", "startYear": 1800}]}
                """)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors[*].field", containsInAnyOrder(
                        "firstName", "email", "yearsOfExperience", "links[0].url", "education[0].startYear")));

        send(post(CANDIDATES), """
                {"firstName": "R", "lastName": "S", "email": "r@example.com",
                 "experience": [{"title": "Dev", "company": "Initech", "startDate": "2022-01-01", "endDate": "2020-01-01"}]}
                """)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("Experience at Initech ends before it starts"));
    }

    @Test
    void searchFilters() throws Exception {
        String riya = createCandidateJson("""
                {"firstName": "Riya", "lastName": "Sharma", "email": "riya@example.com", "headline": "Payments backend",
                 "location": "Pune", "yearsOfExperience": 6, "source": "REFERRAL", "skills": ["Java", "Kafka"]}
                """);
        String arjun = createCandidateJson("""
                {"firstName": "Arjun", "lastName": "Mehta", "email": "arjun@example.com", "headline": "Frontend",
                 "location": "Bengaluru", "yearsOfExperience": 2, "source": "LINKEDIN", "skills": ["Angular"]}
                """);

        expectIds(get(CANDIDATES), riya, arjun);
        expectIds(get(CANDIDATES).param("q", "riya sharma"), riya);       // full name
        expectIds(get(CANDIDATES).param("q", "ARJUN@"), arjun);           // email
        expectIds(get(CANDIDATES).param("q", "payments"), riya);          // headline
        expectIds(get(CANDIDATES).param("skill", "kafka"), riya);
        expectIds(get(CANDIDATES).param("location", "bengal"), arjun);
        expectIds(get(CANDIDATES).param("source", "LINKEDIN"), arjun);
        expectIds(get(CANDIDATES).param("minYearsOfExperience", "5"), riya);
        expectIds(get(CANDIDATES).param("q", "%"));

        send(get(CANDIDATES).param("sort", "createdByUserId")).andExpect(status().isBadRequest());
    }

    // ---- resumes --------------------------------------------------------------------------------

    @Test
    void uploadListDownloadDelete() throws Exception {
        String candidateId = createCandidate("Riya", "riya@example.com");
        String resumes = CANDIDATES + "/" + candidateId + "/resumes";

        String resumeJson = upload(resumes, "C:\\docs\\Riya CV.PDF", "application/octet-stream", TestFiles.pdf())
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, matchesPattern(".*/resumes/[0-9a-f-]{36}/content$")))
                .andExpect(jsonPath("$.fileName").value("Riya CV.pdf"))
                .andExpect(jsonPath("$.format").value("PDF"))              // detected, not the client's header
                .andExpect(jsonPath("$.contentType").value("application/pdf"))
                .andExpect(jsonPath("$.sizeBytes").value(TestFiles.pdf().length))
                .andExpect(jsonPath("$.sha256").value(matchesPattern("[0-9a-f]{64}")))
                .andExpect(jsonPath("$.storageKey").doesNotExist())
                .andReturn().getResponse().getContentAsString();
        String resumeId = JsonPath.read(resumeJson, "$.id");
        upload(resumes, "cv.docx", "application/pdf", TestFiles.docx())
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.format").value("DOCX"));

        send(get(resumes)).andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].format").value("DOCX")); // newest first
        assertThat(storedFiles()).hasSize(2);

        send(get(resumes + "/" + resumeId + "/content"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_TYPE, "application/pdf"))
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, matchesPattern("attachment; filename=.*")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(TestFiles.pdf()));

        send(get("/api/v1/audit-logs").param("action", "RESUME_DOWNLOADED"))
                .andExpect(jsonPath("$.content[0].targetId").value(resumeId));

        send(delete(resumes + "/" + resumeId)).andExpect(status().isNoContent());
        send(get(resumes + "/" + resumeId + "/content")).andExpect(status().isNotFound());
        assertThat(storedFiles()).as("the file is removed after the commit").hasSize(1);
    }

    @Test
    void rejectedUploadsStoreNothing() throws Exception {
        String resumes = CANDIDATES + "/" + createCandidate("Riya", "riya@example.com") + "/resumes";

        upload(resumes, "resume.pdf", "application/pdf", TestFiles.exe())
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_FILE_TYPE"));
        upload(resumes, "resume.docx", "application/octet-stream", TestFiles.docm())
                .andExpect(status().isUnsupportedMediaType());
        byte[] tooBig = new byte[5 * 1024 * 1024 + 1];
        System.arraycopy(TestFiles.pdf(), 0, tooBig, 0, TestFiles.pdf().length);
        upload(resumes, "big.pdf", "application/pdf", tooBig)
                .andExpect(status().isContentTooLarge())
                .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
        upload(resumes, "empty.pdf", "application/pdf", new byte[0]).andExpect(status().isBadRequest());
        send(multipart(resumes)).andExpect(status().isBadRequest()); // no "file" part at all

        send(get(resumes)).andExpect(jsonPath("$", hasSize(0)));
        assertThat(storedFiles()).isEmpty();
    }

    @Test
    void aResumeIsOnlyReachableThroughItsOwnCandidate() throws Exception {
        String riya = createCandidate("Riya", "riya@example.com");
        String arjun = createCandidate("Arjun", "arjun@example.com");
        String resumeId = JsonPath.read(upload(CANDIDATES + "/" + riya + "/resumes", "cv.pdf", "application/pdf", TestFiles.pdf())
                .andReturn().getResponse().getContentAsString(), "$.id");

        send(get(CANDIDATES + "/" + arjun + "/resumes/" + resumeId + "/content")).andExpect(status().isNotFound());
        send(delete(CANDIDATES + "/" + arjun + "/resumes/" + resumeId)).andExpect(status().isNotFound());
    }

    @Test
    void deletingACandidateErasesProfileResumesAndFiles() throws Exception {
        String candidateId = createCandidate("Riya", "riya@example.com");
        upload(CANDIDATES + "/" + candidateId + "/resumes", "a.pdf", "application/pdf", TestFiles.pdf()).andExpect(status().isCreated());
        upload(CANDIDATES + "/" + candidateId + "/resumes", "b.docx", "application/pdf", TestFiles.docx()).andExpect(status().isCreated());

        send(delete(CANDIDATES + "/" + candidateId)).andExpect(status().isNoContent());

        send(get(CANDIDATES + "/" + candidateId)).andExpect(status().isNotFound());
        send(get(CANDIDATES + "/" + candidateId + "/resumes")).andExpect(status().isNotFound());
        assertThat(storedFiles()).isEmpty();
        String audit = send(get("/api/v1/audit-logs").param("action", "CANDIDATE_DELETED"))
                .andExpect(jsonPath("$.content[0].targetId").value(candidateId))
                .andExpect(jsonPath("$.content[0].details").value("resumes=2"))
                .andReturn().getResponse().getContentAsString();
        assertThat(audit).as("the audit trail must not keep the erased personal data").doesNotContain("riya@example.com");
    }

    // ---- helpers --------------------------------------------------------------------------------

    /** Files of THIS test's organization only (other tests share the same storage root). */
    private java.util.List<Path> storedFiles() throws IOException {
        Path dir = storageProperties.localRoot().resolve("resumes").resolve(orgId);
        if (!Files.exists(dir)) {
            return java.util.List.of();
        }
        try (Stream<Path> files = Files.list(dir)) {
            return files.toList();
        }
    }

    private ResultActions upload(String url, String fileName, String declaredType, byte[] bytes) throws Exception {
        return send(multipart(url).file(new MockMultipartFile("file", fileName, declaredType, bytes)));
    }

    private void expectIds(MockHttpServletRequestBuilder request, String... ids) throws Exception {
        send(request.param("size", "50")).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].id", containsInAnyOrder((Object[]) ids)));
    }

    private String createCandidate(String firstName, String email) throws Exception {
        return createCandidateJson(candidate(firstName, email));
    }

    private String createCandidateJson(String json) throws Exception {
        return JsonPath.read(send(post(CANDIDATES), json).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString(), "$.id");
    }

    private static String candidate(String firstName, String email) {
        return """
                {"firstName": "%s", "lastName": "Test", "email": "%s"}
                """.formatted(firstName, email);
    }

    /** The common base type: in Spring 7 the multipart builder no longer extends MockHttpServletRequestBuilder. */
    private ResultActions send(AbstractMockHttpServletRequestBuilder<?> request) throws Exception {
        return mockMvc.perform(request.header(HttpHeaders.AUTHORIZATION, admin.bearer()));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String json) throws Exception {
        return send(request.contentType(MediaType.APPLICATION_JSON).content(json));
    }
}
