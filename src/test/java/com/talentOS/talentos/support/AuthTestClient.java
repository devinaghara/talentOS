package com.talentOS.talentos.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.UUID;

import com.jayway.jsonpath.JsonPath;

import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

/** Drives the real auth endpoints from integration tests (no shortcuts around security). */
public final class AuthTestClient {

    public static final String PASSWORD = "correct-horse-battery";

    private final MockMvc mockMvc;

    public AuthTestClient(MockMvc mockMvc) {
        this.mockMvc = mockMvc;
    }

    /** Unique suffix so tests that really commit never collide on email/slug. */
    public static String unique() {
        return UUID.randomUUID().toString().substring(0, 8);
    }

    public static String bearer(String accessToken) {
        return "Bearer " + accessToken;
    }

    /** The full happy path a new customer goes through: sign up → click the emailed link → log in. */
    public Session register(String organizationName, String email) throws Exception {
        registerRaw(organizationName, email).andExpect(status().isCreated());
        verifyEmail(email);
        return login(email, PASSWORD);
    }

    /** "Clicks" the verification link from the newest verification email sent to this address. */
    public void verifyEmail(String email) throws Exception {
        verifyEmailRaw(TestMailbox.takeToken(email, TestMailbox.Kind.VERIFICATION)).andExpect(status().isNoContent());
    }

    public ResultActions verifyEmailRaw(String token) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/verify-email").contentType(MediaType.APPLICATION_JSON).content("""
                {"token": "%s"}
                """.formatted(token)));
    }

    public ResultActions requestPasswordResetRaw(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/password-reset").contentType(MediaType.APPLICATION_JSON).content("""
                {"email": "%s"}
                """.formatted(email)));
    }

    public ResultActions resendVerificationRaw(String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/verify-email/resend").contentType(MediaType.APPLICATION_JSON).content("""
                {"email": "%s"}
                """.formatted(email)));
    }

    public ResultActions confirmPasswordResetRaw(String token, String newPassword) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/password-reset/confirm").contentType(MediaType.APPLICATION_JSON).content("""
                {"token": "%s", "newPassword": "%s"}
                """.formatted(token, newPassword)));
    }

    public ResultActions registerRaw(String organizationName, String email) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/register").contentType(MediaType.APPLICATION_JSON).content("""
                {"organizationName": "%s", "firstName": "Test", "lastName": "Owner",
                 "email": "%s", "password": "%s"}
                """.formatted(organizationName, email, PASSWORD)));
    }

    public Session login(String email, String password) throws Exception {
        String body = loginRaw(email, password)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return Session.from(body);
    }

    public ResultActions loginRaw(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON).content("""
                {"email": "%s", "password": "%s"}
                """.formatted(email, password)));
    }

    public ResultActions refreshRaw(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/refresh").contentType(MediaType.APPLICATION_JSON).content("""
                {"refreshToken": "%s"}
                """.formatted(refreshToken)));
    }

    public ResultActions logoutRaw(String refreshToken) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/logout").contentType(MediaType.APPLICATION_JSON).content("""
                {"refreshToken": "%s"}
                """.formatted(refreshToken)));
    }

    public record Session(String accessToken, String refreshToken) {

        public static Session from(String authResponseJson) {
            return new Session(JsonPath.read(authResponseJson, "$.accessToken"),
                    JsonPath.read(authResponseJson, "$.refreshToken"));
        }

        public String bearer() {
            return AuthTestClient.bearer(accessToken);
        }
    }
}
