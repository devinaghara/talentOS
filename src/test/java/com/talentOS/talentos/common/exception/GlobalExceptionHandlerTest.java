package com.talentOS.talentos.common.exception;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Instant;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@WebMvcTest(controllers = GlobalExceptionHandlerTest.ThrowingController.class)
@Import(GlobalExceptionHandlerTest.ThrowingController.class)
class GlobalExceptionHandlerTest {

    private static final Instant NOW = Instant.parse("2026-10-10T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void fixClock() {
        when(clock.instant()).thenReturn(NOW);
    }

    @Test
    void bodyValidationErrorsAreReportedPerField() throws Exception {
        mockMvc.perform(post("/test/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "", "contactEmail": "not-an-email"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.timestamp").value("2026-10-10T10:00:00Z"))
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("Validation failed"))
                .andExpect(jsonPath("$.path").value("/test/jobs"))
                .andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].field").value("contactEmail"))
                .andExpect(jsonPath("$.errors[0].message").value("Contact email must be a valid email address"))
                .andExpect(jsonPath("$.errors[1].field").value("title"))
                .andExpect(jsonPath("$.errors[1].message").value("Title is required"))
                // rejected input is never echoed back
                .andExpect(content().string(not(containsString("not-an-email"))));
    }

    @Test
    void malformedJsonDoesNotLeakParserDetails() throws Exception {
        mockMvc.perform(post("/test/jobs")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\": "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"))
                .andExpect(jsonPath("$.errors", hasSize(0)))
                .andExpect(content().string(not(containsString("jackson"))));
    }

    @Test
    void wrongPathVariableTypeIsInvalidParameter() throws Exception {
        mockMvc.perform(get("/test/jobs/abc"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.message").value("Invalid value for parameter 'id'"));
    }

    @Test
    void constraintOnRequestParamIsValidationError() throws Exception {
        mockMvc.perform(get("/test/jobs").param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.errors[0].field").value("size"))
                .andExpect(jsonPath("$.errors[0].message").value("Size must be at least 1"));
    }

    @Test
    void missingRequestParamIsInvalidParameter() throws Exception {
        mockMvc.perform(get("/test/jobs"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_PARAMETER"))
                .andExpect(jsonPath("$.message").value("Required parameter 'size' is missing"));
    }

    @Test
    void resourceNotFoundIs404() throws Exception {
        mockMvc.perform(get("/test/jobs/42"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("RESOURCE_NOT_FOUND"))
                .andExpect(jsonPath("$.message").value("Job with id '42' was not found"))
                .andExpect(jsonPath("$.path").value("/test/jobs/42"));
    }

    @Test
    void conflictIs409() throws Exception {
        mockMvc.perform(post("/test/conflict"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.message").value("Organization slug 'acme' is already taken"));
    }

    @Test
    void unexpectedExceptionReturnsGenericMessage() throws Exception {
        mockMvc.perform(get("/test/boom"))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.message").value("An unexpected error occurred"))
                .andExpect(content().string(not(containsString("secret"))))
                .andExpect(content().string(not(containsString("IllegalStateException"))));
    }

    @Test
    void unsupportedMethodIs405WithAllowHeader() throws Exception {
        mockMvc.perform(put("/test/boom"))
                .andExpect(status().isMethodNotAllowed())
                .andExpect(header().string("Allow", "GET"))
                .andExpect(jsonPath("$.code").value("METHOD_NOT_ALLOWED"));
    }

    @Test
    void unsupportedContentTypeIs415() throws Exception {
        mockMvc.perform(post("/test/jobs")
                        .contentType(MediaType.TEXT_PLAIN)
                        .content("hello"))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(jsonPath("$.code").value("UNSUPPORTED_MEDIA_TYPE"));
    }

    @Test
    void unknownEndpointIs404() throws Exception {
        mockMvc.perform(get("/test/does-not-exist"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ENDPOINT_NOT_FOUND"))
                .andExpect(jsonPath("$.path").value("/test/does-not-exist"));
    }

    // ---- test-only fixtures ---------------------------------------------------------------

    record CreateJobRequest(
            @NotBlank(message = "Title is required")
            @Size(max = 200, message = "Title must be at most 200 characters")
            String title,

            @Email(message = "Contact email must be a valid email address")
            String contactEmail
    ) {
    }

    @RestController
    @RequestMapping("/test")
    static class ThrowingController {

        @PostMapping("/jobs")
        String create(@Valid @RequestBody CreateJobRequest request) {
            return "ok";
        }

        @GetMapping("/jobs")
        String list(@RequestParam @Min(value = 1, message = "Size must be at least 1") int size) {
            return "ok";
        }

        @GetMapping("/jobs/{id}")
        String get(@PathVariable Long id) {
            throw new ResourceNotFoundException("Job", id);
        }

        @PostMapping("/conflict")
        String conflict() {
            throw new ConflictException("Organization slug 'acme' is already taken");
        }

        @GetMapping("/boom")
        String boom() {
            throw new IllegalStateException("secret: db password is hunter2");
        }
    }
}
