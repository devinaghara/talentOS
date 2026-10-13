package com.talentOS.talentos.common.health;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;

import javax.sql.DataSource;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class HealthService {

    private static final Logger log = LoggerFactory.getLogger(HealthService.class);
    private static final int DATABASE_TIMEOUT_SECONDS = 2;

    private final DataSource dataSource;
    private final Clock clock;
    private final String applicationName;

    public HealthService(DataSource dataSource,
                         Clock clock,
                         @Value("${spring.application.name}") String applicationName) {
        this.dataSource = dataSource;
        this.clock = clock;
        this.applicationName = applicationName;
    }

    public HealthResponse check() {
        HealthStatus database = checkDatabase();
        return new HealthResponse(database, applicationName, database, Instant.now(clock));
    }

    private HealthStatus checkDatabase() {
        // try-with-resources returns the connection to the pool even if isValid() throws.
        try (Connection connection = dataSource.getConnection()) {
            return connection.isValid(DATABASE_TIMEOUT_SECONDS) ? HealthStatus.UP : HealthStatus.DOWN;
        } catch (SQLException ex) {
            log.warn("Database health check failed: {}", ex.getClass().getSimpleName());
            return HealthStatus.DOWN;
        }
    }
}
