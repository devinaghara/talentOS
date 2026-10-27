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

    public Session register(String organizationName, String email) throws Exception {
        String body = registerRaw(organizationName, email)
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return Session.from(body);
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
