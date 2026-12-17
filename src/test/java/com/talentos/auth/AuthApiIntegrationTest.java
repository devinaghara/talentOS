package com.talentos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import com.talentos.auth.service.AccessTokenService;
import com.talentos.organization.repository.OrganizationRepository;
import com.talentos.support.AuthTestClient;
import com.talentos.support.AuthTestClient.Session;
import org.springframework.context.annotation.Import;
import com.talentos.support.TestcontainersConfiguration;

/**
 * Deliberately NOT @Transactional: every request really commits, exactly like production.
 * That is the only way to verify transaction behavior (atomic registration, revocation that
 * survives an exception). Each test uses unique emails/slugs; the schema is dropped at the end.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthApiIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private AccessTokenService accessTokenService;

    private AuthTestClient auth;
    private String id;

    @BeforeEach
    void setUp() {
        auth = new AuthTestClient(mockMvc);
        id = AuthTestClient.unique();
    }

    @Test
    void registerCreatesOrganizationAndOwnerThenVerifiedOwnerCanLogIn() throws Exception {
        auth.registerRaw("Acme " + id, "Owner." + id + "@Acme.COM")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("owner." + id + "@acme.com"))
                .andExpect(jsonPath("$.nextStep").value("VERIFY_EMAIL"))
                .andExpect(jsonPath("$.accessToken").doesNotExist()) // no session before verification
                .andExpect(jsonPath("$.refreshToken").doesNotExist());

        auth.verifyEmail("owner." + id + "@acme.com");
        MockHttpServletResponse body = auth.loginRaw("owner." + id + "@acme.com", AuthTestClient.PASSWORD)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andExpect(jsonPath("$.refreshToken").doesNotExist()) // cookie only: never readable by page JavaScript
                .andReturn().getResponse();
        Session session = Session.from(body);

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, session.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("owner." + id + "@acme.com")) // normalized
                .andExpect(jsonPath("$.role").value("ORG_ADMIN"))
                .andExpect(jsonPath("$.organization.slug").value("acme-" + id))
                .andExpect(jsonPath("$.organization.status").value("ACTIVE"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registrationIsAtomic() throws Exception {
        String email = "owner-" + id + "@acme.com";
        auth.register("First " + id, email);

        // Second sign-up reuses the email: the organization row is inserted first, then the user insert fails.
        auth.registerRaw("Second " + id, email)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("A user with this email already exists"));

        // The whole transaction rolled back: no orphan organization was left behind.
        assertThat(organizationRepository.existsBySlug("second-" + id)).isFalse();
    }

    @Test
    void emailUniquenessIsCaseInsensitive() throws Exception {
        auth.register("Case " + id, "case-" + id + "@acme.com");

        auth.registerRaw("Case Two " + id, "CASE-" + id + "@ACME.com")
                .andExpect(status().isConflict());
    }

    @Test
    void invalidRegistrationReportsFields() throws Exception {
        mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"organizationName\": \"\", \"email\": \"nope\", \"password\": \"short\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[?(@.field == 'email')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'password')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'organizationName')]").exists())
                .andExpect(jsonPath("$.errors[?(@.field == 'firstName')]").exists());
    }

    @Test
    void loginFailuresAllLookTheSame() throws Exception {
        String email = "login-" + id + "@acme.com";
        auth.register("Login " + id, email);

        auth.login(email, AuthTestClient.PASSWORD); // correct credentials work

        auth.loginRaw(email, "wrong-password-123")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
        auth.loginRaw("nobody-" + id + "@acme.com", AuthTestClient.PASSWORD)
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));
    }

    @Test
    void refreshRotatesAndDetectsReuse() throws Exception {
        Session first = auth.register("Rotate " + id, "rotate-" + id + "@acme.com");

        Session second = Session.from(auth.refreshRaw(first.refreshToken())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshToken").doesNotExist())
                .andReturn().getResponse());
        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, second.bearer()))
                .andExpect(status().isOk());

        // Replaying the old (rotated) token = theft signal → 401 ...
        auth.refreshRaw(first.refreshToken())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid or expired refresh token"));
        // ... and the whole family is revoked, including the legitimate newest token.
        // (Only true because the revocation was committed despite the exception: noRollbackFor.)
        auth.refreshRaw(second.refreshToken())
                .andExpect(status().isUnauthorized());
    }

    @Test
    void refreshTokenTravelsOnlyInAHardenedCookie() throws Exception {
        String email = "cookie-" + id + "@acme.com";
        auth.register("Cookie " + id, email);

        String setCookie = auth.loginRaw(email, AuthTestClient.PASSWORD).andExpect(status().isOk())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie)
                .startsWith("talentos_refresh=")
                .contains("Path=/api/v1/auth", "HttpOnly", "SameSite=Strict", "Secure")
                .containsPattern("Max-Age=1209[56]\\d\\d"); // ~14 days, the refresh-token lifetime

        // No cookie (or an absurd one) → 401 before touching the database; no body field is accepted any more.
        mockMvc.perform(post("/api/v1/auth/refresh")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid or expired refresh token"));
        auth.refreshRaw("x".repeat(500)).andExpect(status().isUnauthorized());
    }

    @Test
    void logoutClearsTheCookie() throws Exception {
        Session session = auth.register("Clear " + id, "clear-" + id + "@acme.com");

        String setCookie = auth.logoutRaw(session.refreshToken()).andExpect(status().isNoContent())
                .andReturn().getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).startsWith("talentos_refresh=;").contains("Max-Age=0", "Path=/api/v1/auth");
        // Even without a cookie: logging out always succeeds and always clears.
        mockMvc.perform(post("/api/v1/auth/logout")).andExpect(status().isNoContent())
                .andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));
    }

    @Test
    void logoutRevokesTheSessionAndIsIdempotent() throws Exception {
        Session session = auth.register("Logout " + id, "logout-" + id + "@acme.com");

        auth.logoutRaw(session.refreshToken()).andExpect(status().isNoContent());
        auth.refreshRaw(session.refreshToken()).andExpect(status().isUnauthorized());

        auth.logoutRaw(session.refreshToken()).andExpect(status().isNoContent());
        auth.logoutRaw("never-issued-token").andExpect(status().isNoContent());
    }

    @Test
    void separateLoginsAreSeparateSessions() throws Exception {
        String email = "devices-" + id + "@acme.com";
        Session laptop = auth.register("Devices " + id, email);
        Session phone = auth.login(email, AuthTestClient.PASSWORD);

        auth.logoutRaw(laptop.refreshToken()).andExpect(status().isNoContent());

        // Logging out on one device does not log out the other.
        auth.refreshRaw(phone.refreshToken()).andExpect(status().isOk());
    }

    @Test
    void usersOfSuspendedOrganizationCannotLogInOrRefresh() throws Exception {
        String email = "suspended-" + id + "@acme.com";
        Session session = auth.register("Suspended " + id, email);
        String organizationId = JsonPath.read(mockMvc.perform(get("/api/v1/auth/me")
                        .header(HttpHeaders.AUTHORIZATION, session.bearer()))
                .andReturn().getResponse().getContentAsString(), "$.organization.id");

        String superAdmin = accessTokenService.issue(UUID.randomUUID(), null, "SUPER_ADMIN").value();
        mockMvc.perform(post("/api/v1/organizations/" + organizationId + "/suspend")
                        .header(HttpHeaders.AUTHORIZATION, AuthTestClient.bearer(superAdmin)))
                .andExpect(status().isOk());

        auth.loginRaw(email, AuthTestClient.PASSWORD).andExpect(status().isUnauthorized());
        auth.refreshRaw(session.refreshToken()).andExpect(status().isUnauthorized());
    }

    @Test
    void meRequiresAValidAccessToken() throws Exception {
        mockMvc.perform(get("/api/v1/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

        mockMvc.perform(get("/api/v1/auth/me").header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer"))
                .andExpect(jsonPath("$.message").value("Invalid or expired access token"));
    }
}
