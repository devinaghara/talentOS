package com.talentOS.talentos.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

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

import com.talentOS.talentos.common.mail.EmailMessage;
import com.talentOS.talentos.support.AuthTestClient;
import com.talentOS.talentos.support.AuthTestClient.Session;
import com.talentOS.talentos.support.TestMailbox;
import com.talentOS.talentos.support.TestMailbox.Kind;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * Email verification and password reset, end to end through the real endpoints. Emails are captured by
 * TestMailbox; tokens are read from the link in the email body, exactly as a user would get them.
 * Not @Transactional: emails are sent only after a real commit.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AccountEmailFlowsIntegrationTest {

    private static final String NEW_PASSWORD = "a-brand-new-passphrase";

    @Autowired
    private MockMvc mockMvc;

    private AuthTestClient auth;
    private String id;

    @BeforeEach
    void setUp() {
        auth = new AuthTestClient(mockMvc);
        id = AuthTestClient.unique();
    }

    // ---- email verification ---------------------------------------------------------------

    @Test
    void verificationEmailContainsAWebAppLinkAndNoSecretsBesideTheToken() throws Exception {
        String email = "owner-" + id + "@verify.com";
        auth.registerRaw("Verify " + id, email).andExpect(status().isCreated());

        EmailMessage message = TestMailbox.take(email, Kind.VERIFICATION);
        assertThat(message.body()).contains("Hi Test,").contains("http://localhost:4200/verify-email?token=")
                .contains("expires in 24 hours").doesNotContain(AuthTestClient.PASSWORD);
        assertThat(message.toString()).as("toString must never print the link").doesNotContain("token=");
    }

    @Test
    void unverifiedUserCannotLogInButWrongPasswordStillLooksLikeAnyOtherFailure() throws Exception {
        String email = "owner-" + id + "@verify.com";
        auth.registerRaw("Unverified " + id, email).andExpect(status().isCreated());

        auth.loginRaw(email, AuthTestClient.PASSWORD)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("EMAIL_NOT_VERIFIED"));
        // Without the password, "unverified" is never revealed: same 401 as an unknown account.
        auth.loginRaw(email, "wrong-password-123")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Invalid email or password"));

        auth.verifyEmail(email);
        auth.login(email, AuthTestClient.PASSWORD);
    }

    @Test
    void verificationLinkWorksOnlyOnce() throws Exception {
        String email = "owner-" + id + "@verify.com";
        auth.registerRaw("Once " + id, email).andExpect(status().isCreated());
        String token = TestMailbox.takeToken(email, Kind.VERIFICATION);

        auth.verifyEmailRaw(token).andExpect(status().isNoContent());
        auth.verifyEmailRaw(token)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ACCOUNT_TOKEN"));
    }

    @Test
    void garbageTokensAreRejectedWithTheSameError() throws Exception {
        auth.verifyEmailRaw("not-a-real-token").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ACCOUNT_TOKEN"));
        auth.confirmPasswordResetRaw("not-a-real-token", NEW_PASSWORD).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ACCOUNT_TOKEN"));
    }

    @Test
    void resendRespectsTheCooldownAndRetiresTheOlderLink() throws Exception {
        String email = "owner-" + id + "@verify.com";
        auth.registerRaw("Resend " + id, email).andExpect(status().isCreated());
        String first = TestMailbox.takeToken(email, Kind.VERIFICATION);

        auth.resendVerificationRaw(email).andExpect(status().isAccepted()); // within the cooldown: silently nothing
        assertThat(TestMailbox.count(email, Kind.VERIFICATION)).isZero();

        Thread.sleep(1_100); // test cooldown is 1s
        auth.resendVerificationRaw(email).andExpect(status().isAccepted());
        String second = TestMailbox.takeToken(email, Kind.VERIFICATION);

        assertThat(second).isNotEqualTo(first);
        auth.verifyEmailRaw(first).andExpect(status().isBadRequest()); // superseded
        auth.verifyEmailRaw(second).andExpect(status().isNoContent());
    }

    @Test
    void resendAnswersTheSameForUnknownAndAlreadyVerifiedAddresses() throws Exception {
        String verified = "owner-" + id + "@verify.com";
        auth.register("Known " + id, verified);
        String unknown = "nobody-" + id + "@verify.com";

        auth.resendVerificationRaw(verified).andExpect(status().isAccepted());
        auth.resendVerificationRaw(unknown).andExpect(status().isAccepted());

        assertThat(TestMailbox.count(verified, Kind.VERIFICATION)).isZero();
        assertThat(TestMailbox.count(unknown, Kind.VERIFICATION)).isZero();
    }

    @Test
    void membersAddedByAnAdminMustVerifyToo() throws Exception {
        Session admin = auth.register("Team " + id, "admin-" + id + "@verify.com");
        String memberEmail = "member-" + id + "@verify.com";
        mockMvc.perform(post("/api/v1/users").header(HttpHeaders.AUTHORIZATION, admin.bearer())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                                {"email": "%s", "firstName": "Mia", "lastName": "M", "role": "RECRUITER", "password": "%s"}
                                """.formatted(memberEmail, AuthTestClient.PASSWORD)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.emailVerified").value(false));

        auth.loginRaw(memberEmail, AuthTestClient.PASSWORD).andExpect(status().isForbidden());
        assertThat(TestMailbox.take(memberEmail, Kind.VERIFICATION).body()).contains("Hi Mia,");
    }

    // ---- password reset -------------------------------------------------------------------

    @Test
    void passwordResetChangesThePasswordAndSignsOutEverywhere() throws Exception {
        String email = "owner-" + id + "@reset.com";
        Session oldSession = auth.register("Reset " + id, email);

        auth.requestPasswordResetRaw(email).andExpect(status().isAccepted());
        EmailMessage message = TestMailbox.take(email, Kind.PASSWORD_RESET);
        assertThat(message.body()).contains("http://localhost:4200/reset-password?token=").contains("30 minutes");
        String token = TestMailbox.tokenIn(message);

        auth.confirmPasswordResetRaw(token, NEW_PASSWORD).andExpect(status().isNoContent());

        auth.refreshRaw(oldSession.refreshToken()).andExpect(status().isUnauthorized()); // old sessions are dead
        auth.loginRaw(email, AuthTestClient.PASSWORD).andExpect(status().isUnauthorized()); // old password too
        auth.login(email, NEW_PASSWORD);
        auth.confirmPasswordResetRaw(token, "yet-another-password").andExpect(status().isBadRequest()); // single use
    }

    @Test
    void resetRequestsForUnknownAddressesLookExactlyLikeRealOnes() throws Exception {
        String unknown = "nobody-" + id + "@reset.com";
        auth.requestPasswordResetRaw(unknown).andExpect(status().isAccepted());
        assertThat(TestMailbox.count(unknown, Kind.PASSWORD_RESET)).isZero();
    }

    @Test
    void aTokenOnlyWorksForItsOwnPurpose() throws Exception {
        String email = "owner-" + id + "@reset.com";
        auth.registerRaw("Purpose " + id, email).andExpect(status().isCreated());
        String verificationToken = TestMailbox.takeToken(email, Kind.VERIFICATION);

        auth.confirmPasswordResetRaw(verificationToken, NEW_PASSWORD)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_ACCOUNT_TOKEN"));
        auth.verifyEmailRaw(verificationToken).andExpect(status().isNoContent()); // still unused, still valid
    }

    @Test
    void resettingThePasswordAlsoVerifiesTheEmail() throws Exception {
        String email = "owner-" + id + "@reset.com";
        auth.registerRaw("Never Verified " + id, email).andExpect(status().isCreated());

        auth.requestPasswordResetRaw(email).andExpect(status().isAccepted());
        auth.confirmPasswordResetRaw(TestMailbox.takeToken(email, Kind.PASSWORD_RESET), NEW_PASSWORD)
                .andExpect(status().isNoContent());

        auth.login(email, NEW_PASSWORD); // the link proved the mailbox, so no separate verification is needed
    }

    @Test
    void invalidNewPasswordDoesNotSpendTheLink() throws Exception {
        String email = "owner-" + id + "@reset.com";
        auth.register("Weak " + id, email);
        auth.requestPasswordResetRaw(email).andExpect(status().isAccepted());
        String token = TestMailbox.takeToken(email, Kind.PASSWORD_RESET);

        auth.confirmPasswordResetRaw(token, "short").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        auth.confirmPasswordResetRaw(token, NEW_PASSWORD).andExpect(status().isNoContent());
    }

    @Test
    void theOrganizationsAuditLogShowsTheWholeStory() throws Exception {
        String email = "owner-" + id + "@reset.com";
        auth.registerRaw("Story " + id, email).andExpect(status().isCreated());
        auth.loginRaw(email, AuthTestClient.PASSWORD).andExpect(status().isForbidden()); // not verified yet
        auth.verifyEmail(email);
        auth.requestPasswordResetRaw(email).andExpect(status().isAccepted());
        auth.confirmPasswordResetRaw(TestMailbox.takeToken(email, Kind.PASSWORD_RESET), NEW_PASSWORD)
                .andExpect(status().isNoContent());
        Session admin = auth.login(email, NEW_PASSWORD);

        String trail = mockMvc.perform(get("/api/v1/audit-logs").param("size", "100")
                        .header(HttpHeaders.AUTHORIZATION, admin.bearer()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        List<String> actions = JsonPath.read(trail, "$.content[*].action");
        assertThat(actions).contains("ORGANIZATION_REGISTERED", "LOGIN_FAILED", "EMAIL_VERIFIED",
                "PASSWORD_RESET_REQUESTED", "PASSWORD_RESET_COMPLETED", "LOGIN_SUCCEEDED");
        List<String> failureReasons = JsonPath.read(trail, "$.content[?(@.action == 'LOGIN_FAILED')].details");
        assertThat(failureReasons).containsExactly("reason=EmailNotVerified");
        assertThat(trail).doesNotContain(NEW_PASSWORD).doesNotContain("token=");
    }
}
