package com.talentOS.talentos.user;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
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
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/** Not @Transactional: requests commit for real (see AuthApiIntegrationTest). */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserApiIntegrationTest {

    private static final String USERS = "/api/v1/users";

    @Autowired
    private MockMvc mockMvc;

    private AuthTestClient auth;
    private String id;
    private Session admin;

    @BeforeEach
    void setUp() throws Exception {
        auth = new AuthTestClient(mockMvc);
        id = AuthTestClient.unique();
        admin = auth.register("Acme " + id, "admin-" + id + "@acme.com");
    }

    @Test
    void orgAdminAddsMemberWhoCanLogIn() throws Exception {
        String email = "recruiter-" + id + "@acme.com";
        createUser(admin, email, "RECRUITER")
                .andExpect(status().isCreated())
                .andExpect(header().string(HttpHeaders.LOCATION, matchesPattern(".*/api/v1/users/[0-9a-f-]{36}$")))
                .andExpect(jsonPath("$.role").value("RECRUITER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        auth.verifyEmail(email);
        Session recruiter = auth.login(email, AuthTestClient.PASSWORD);

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, recruiter.bearer()))
                .andExpect(jsonPath("$.role").value("RECRUITER"))
                .andExpect(jsonPath("$.organization.slug").value("acme-" + id));
    }

    @Test
    void membersCanReadButOnlyAdminsCanWrite() throws Exception {
        String email = "reader-" + id + "@acme.com";
        createUser(admin, email, "INTERVIEWER").andExpect(status().isCreated());
        auth.verifyEmail(email);
        Session interviewer = auth.login(email, AuthTestClient.PASSWORD);

        mockMvc.perform(get(USERS).header(HttpHeaders.AUTHORIZATION, interviewer.bearer()))
                .andExpect(status().isOk());

        createUser(interviewer, "sneaky-" + id + "@acme.com", "ORG_ADMIN")
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void organizationsCannotSeeOrTouchEachOthersUsers() throws Exception {
        Session otherAdmin = auth.register("Globex " + id, "admin-" + id + "@globex.com");
        String globexUserId = idOf(createUser(otherAdmin, "member-" + id + "@globex.com", "RECRUITER")
                .andExpect(status().isCreated()));

        // Acme's admin cannot read, update or disable a Globex user: indistinguishable from "does not exist".
        mockMvc.perform(get(USERS + "/" + globexUserId).header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isNotFound());
        mockMvc.perform(put(USERS + "/" + globexUserId).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\": \"Hacked\", \"lastName\": \"User\", \"role\": \"ORG_ADMIN\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(USERS + "/" + globexUserId + "/disable").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isNotFound());

        // Acme's list contains only Acme members.
        String acmeOrgId = organizationIdOf(admin);
        mockMvc.perform(get(USERS).param("size", "100").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].organizationId", everyItem(is(acmeOrgId))))
                .andExpect(jsonPath("$.content[*].id", not(hasItem(globexUserId))));
    }

    @Test
    void emailIsUniqueAcrossOrganizations() throws Exception {
        Session otherAdmin = auth.register("Initech " + id, "admin-" + id + "@initech.com");

        createUser(otherAdmin, "admin-" + id + "@acme.com", "RECRUITER")
                .andExpect(status().isConflict());
    }

    @Test
    void organizationAlwaysKeepsAnActiveAdmin() throws Exception {
        String adminId = JsonPath.read(me(admin), "$.id");

        // Only admin cannot demote themselves...
        mockMvc.perform(put(USERS + "/" + adminId).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\": \"Test\", \"lastName\": \"Owner\", \"role\": \"RECRUITER\"}"))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("An organization must keep at least one active ORG_ADMIN"));

        // ...nor disable themselves.
        mockMvc.perform(post(USERS + "/" + adminId + "/disable").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.message").value("You cannot disable your own account"));

        // With a second admin, demotion is allowed.
        createUser(admin, "admin2-" + id + "@acme.com", "ORG_ADMIN").andExpect(status().isCreated());
        mockMvc.perform(put(USERS + "/" + adminId).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"firstName\": \"Test\", \"lastName\": \"Owner\", \"role\": \"RECRUITER\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("RECRUITER"));
    }

    @Test
    void disablingAUserRevokesSessionsAndBlocksLogin() throws Exception {
        String email = "leaver-" + id + "@acme.com";
        String userId = idOf(createUser(admin, email, "RECRUITER").andExpect(status().isCreated()));
        auth.verifyEmail(email);
        Session leaver = auth.login(email, AuthTestClient.PASSWORD);

        mockMvc.perform(post(USERS + "/" + userId + "/disable").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));

        auth.refreshRaw(leaver.refreshToken()).andExpect(status().isUnauthorized());
        auth.loginRaw(email, AuthTestClient.PASSWORD).andExpect(status().isUnauthorized());

        mockMvc.perform(post(USERS + "/" + userId + "/enable").header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk());
        auth.login(email, AuthTestClient.PASSWORD);
    }

    @Test
    void invalidInputIsRejected() throws Exception {
        createUser(admin, "bad-role-" + id + "@acme.com", "SUPER_ADMIN") // not an assignable role
                .andExpect(status().isBadRequest());

        mockMvc.perform(post(USERS).header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "long-%s@acme.com", "firstName": "A", "lastName": "B",
                                 "role": "RECRUITER", "password": "%s"}
                                """.formatted(id, "密".repeat(30)))) // 30 chars but 90 bytes
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Password is too long (maximum 72 bytes)"));
    }

    // ---- helpers --------------------------------------------------------------------------

    private ResultActions createUser(Session actor, String email, String role) throws Exception {
        return mockMvc.perform(post(USERS).header(HttpHeaders.AUTHORIZATION, actor.bearer())
                .contentType(MediaType.APPLICATION_JSON).content("""
                        {"email": "%s", "firstName": "Riya", "lastName": "Sharma",
                         "role": "%s", "password": "%s"}
                        """.formatted(email, role, AuthTestClient.PASSWORD)));
    }

    private String me(Session session) throws Exception {
        return mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, session.bearer()))
                .andReturn().getResponse().getContentAsString();
    }

    private String organizationIdOf(Session session) throws Exception {
        return JsonPath.read(me(session), "$.organization.id");
    }

    private static String idOf(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.id");
    }
}
