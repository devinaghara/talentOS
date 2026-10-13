package com.talentOS.talentos.common.health;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import javax.sql.DataSource;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class HealthServiceTest {

    private static final Instant NOW = Instant.parse("2026-10-08T10:00:00Z");

    private DataSource dataSource;
    private Connection connection;
    private HealthService healthService;

    @BeforeEach
    void setUp() {
        dataSource = mock(DataSource.class);
        connection = mock(Connection.class);
        Clock fixedClock = Clock.fixed(NOW, ZoneOffset.UTC);
        healthService = new HealthService(dataSource, fixedClock, "talentos");
    }

    @Test
    void reportsUpWhenDatabaseConnectionIsValid() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(true);

        HealthResponse response = healthService.check();

        assertThat(response.status()).isEqualTo(HealthStatus.UP);
        assertThat(response.database()).isEqualTo(HealthStatus.UP);
        assertThat(response.service()).isEqualTo("talentos");
        assertThat(response.timestamp()).isEqualTo(NOW);
        verify(connection).close();
    }

    @Test
    void reportsDownWhenDatabaseConnectionIsInvalid() throws SQLException {
        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.isValid(anyInt())).thenReturn(false);

        HealthResponse response = healthService.check();

        assertThat(response.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(response.database()).isEqualTo(HealthStatus.DOWN);
        verify(connection).close();
    }

    @Test
    void reportsDownWhenConnectionCannotBeObtained() throws SQLException {
        when(dataSource.getConnection()).thenThrow(new SQLException("connection refused"));

        HealthResponse response = healthService.check();

        assertThat(response.status()).isEqualTo(HealthStatus.DOWN);
        assertThat(response.database()).isEqualTo(HealthStatus.DOWN);
    }
}
