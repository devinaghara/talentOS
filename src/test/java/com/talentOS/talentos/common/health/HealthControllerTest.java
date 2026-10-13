package com.talentOS.talentos.common.health;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import com.talentOS.talentos.common.config.TimeConfig;

@WebMvcTest(HealthController.class)
@Import(TimeConfig.class) // web slices skip @Configuration classes; GlobalExceptionHandler needs the Clock bean
class HealthControllerTest {

    private static final Instant NOW = Instant.parse("2026-10-08T10:00:00Z");

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private HealthService healthService;

    @Test
    void returns200WhenHealthy() throws Exception {
        when(healthService.check())
                .thenReturn(new HealthResponse(HealthStatus.UP, "talentos", HealthStatus.UP, NOW));

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"))
                .andExpect(jsonPath("$.service").value("talentos"))
                .andExpect(jsonPath("$.database").value("UP"))
                .andExpect(jsonPath("$.timestamp").value("2026-10-08T10:00:00Z"));
    }

    @Test
    void returns503WhenDatabaseIsDown() throws Exception {
        when(healthService.check())
                .thenReturn(new HealthResponse(HealthStatus.DOWN, "talentos", HealthStatus.DOWN, NOW));

        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.status").value("DOWN"))
                .andExpect(jsonPath("$.database").value("DOWN"));
    }
}
