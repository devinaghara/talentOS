package com.talentOS.talentos.common.persistence;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.talentOS.talentos.common.config.JpaAuditingConfig;
import com.talentOS.talentos.common.tenant.TenantContext;
import com.talentOS.talentos.common.tenant.TenantHibernateConfig;
import com.talentOS.talentos.common.tenant.TenantIdentifierResolver;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * Runs against the real local PostgreSQL test database (talentos_test).
 * Each test runs in a transaction that is rolled back afterwards.
 */
@DataJpaTest(showSql = false) // SQL is already logged via org.hibernate.SQL in the test profile
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE) // use PostgreSQL, not an in-memory DB
@ActiveProfiles("test")
// Slices skip scanned @Configuration classes. Once any entity uses @TenantId, Hibernate refuses to start
// without a tenant resolver, so every JPA slice must import the tenant setup too.
@Import({TestcontainersConfiguration.class, JpaAuditingConfig.class, TenantHibernateConfig.class, TenantIdentifierResolver.class,
        TenantContext.class})
class BaseEntityIntegrationTest {

    private static final Instant CREATED = Instant.parse("2026-10-12T09:00:00Z");
    private static final Instant MODIFIED = Instant.parse("2026-10-12T10:30:00Z");

    @Autowired
    private SampleEntityRepository repository;

    @Autowired
    private TestEntityManager entityManager;

    @MockitoBean
    private Clock clock;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(CREATED);
    }

    @Test
    void persistAssignsUuidV7AuditTimestampsAndInitialVersion() {
        SampleEntity saved = repository.saveAndFlush(new SampleEntity("Acme"));

        assertThat(saved.getId()).isNotNull();
        assertThat(saved.getId().version()).isEqualTo(7);
        assertThat(saved.getCreatedAt()).isEqualTo(CREATED);
        assertThat(saved.getUpdatedAt()).isEqualTo(CREATED);
        assertThat(saved.getVersion()).isZero();
    }

    @Test
    void updateRefreshesUpdatedAtAndIncrementsVersionButKeepsCreatedAt() {
        SampleEntity saved = repository.saveAndFlush(new SampleEntity("Acme"));

        when(clock.instant()).thenReturn(MODIFIED);
        saved.rename("Acme Corp");
        repository.saveAndFlush(saved);
        entityManager.clear(); // force a real reload from PostgreSQL

        SampleEntity reloaded = repository.findById(saved.getId()).orElseThrow();
        assertThat(reloaded.getName()).isEqualTo("Acme Corp");
        assertThat(reloaded.getCreatedAt()).isEqualTo(CREATED);
        assertThat(reloaded.getUpdatedAt()).isEqualTo(MODIFIED);
        assertThat(reloaded.getVersion()).isEqualTo(1L);
    }

    @Test
    void staleUpdateIsRejectedByOptimisticLocking() {
        SampleEntity saved = repository.saveAndFlush(new SampleEntity("Acme"));
        entityManager.clear();

        // Two "users" load the same row (version 0).
        SampleEntity staleCopy = repository.findById(saved.getId()).orElseThrow();
        entityManager.detach(staleCopy);
        SampleEntity freshCopy = repository.findById(saved.getId()).orElseThrow();

        // The first one saves -> version becomes 1.
        freshCopy.rename("Saved first");
        repository.saveAndFlush(freshCopy);
        entityManager.clear();

        // The second one still holds version 0 -> must fail instead of overwriting.
        staleCopy.rename("Saved second");
        assertThatThrownBy(() -> repository.saveAndFlush(staleCopy))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }

    @Test
    void equalityIsBasedOnIdAndUnsavedEntitiesAreNeverEqual() {
        SampleEntity saved = repository.saveAndFlush(new SampleEntity("Acme"));
        entityManager.clear();
        SampleEntity reloaded = repository.findById(saved.getId()).orElseThrow();

        assertThat(reloaded).isNotSameAs(saved).isEqualTo(saved);
        assertThat(new SampleEntity("A")).isNotEqualTo(new SampleEntity("A"));
    }
}
