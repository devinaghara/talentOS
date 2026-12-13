package com.talentOS.talentos.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * The database for every test: a real PostgreSQL, started in Docker once per test run and thrown away after it.
 *
 * <ul>
 *   <li><b>Same major version as development</b> (18), so tests exercise the database we actually run.</li>
 *   <li><b>One container for the whole JVM</b> (static, started once): Spring creates several application contexts
 *       during a test run (different @MockitoBean sets, slices...) and they all share this database. Flyway migrates it
 *       on the first context; later contexts find it up to date. Starting one container per context would cost
 *       seconds each.</li>
 *   <li><b>@ServiceConnection</b>: Spring Boot reads the container's random host port, user and password and builds the
 *       DataSource from them. No URL is written anywhere.</li>
 *   <li><b>destroyMethod = ""</b>: a context closing must not stop the shared container that other cached contexts still
 *       use. Testcontainers' "Ryuk" helper container removes it when the JVM exits, even after a crash.</li>
 * </ul>
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    private static final PostgreSQLContainer POSTGRES =
            new PostgreSQLContainer(DockerImageName.parse("postgres:18-alpine"))
                    .withDatabaseName("talentos")
                    .withUsername("talentos")
                    .withPassword("talentos");

    static {
        POSTGRES.start();
    }

    @Bean(destroyMethod = "")
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return POSTGRES;
    }
}
