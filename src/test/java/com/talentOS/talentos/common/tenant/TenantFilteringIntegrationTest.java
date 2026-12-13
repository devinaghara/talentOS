package com.talentOS.talentos.common.tenant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.support.TransactionTemplate;

import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.organization.entity.Organization;
import com.talentOS.talentos.organization.repository.OrganizationRepository;
import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.entity.UserRole;
import com.talentOS.talentos.user.repository.UserRepository;
import org.springframework.context.annotation.Import;
import com.talentOS.talentos.support.TestcontainersConfiguration;

/**
 * Pins down exactly what Hibernate's @TenantId does and does not do, at repository level, with
 * real transactions. Each case runs in its own transaction because the tenant is fixed when the
 * Hibernate Session opens (at transaction start).
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class) // real PostgreSQL in Docker, shared by all tests
@ActiveProfiles("test")
class TenantFilteringIntegrationTest {

    @Autowired private UserRepository userRepository;
    @Autowired private OrganizationRepository organizationRepository;
    @Autowired private TenantContext tenantContext;
    @Autowired private TransactionTemplate transaction;

    private Organization acme;
    private Organization globex;
    private User acmeUser;
    private User globexUser;

    @BeforeEach
    void createTwoTenantsAsRoot() {
        String id = UUID.randomUUID().toString().substring(0, 8);
        tenantContext.runAsRoot(() -> transaction.executeWithoutResult(status -> {
            acme = organizationRepository.save(new Organization("Acme " + id, "acme-" + id));
            globex = organizationRepository.save(new Organization("Globex " + id, "globex-" + id));
            acmeUser = userRepository.save(new User(acme, "a-" + id + "@acme.com", "A", "A", UserRole.RECRUITER, "{noop}x"));
            globexUser = userRepository.save(new User(globex, "g-" + id + "@globex.com", "G", "G", UserRole.RECRUITER, "{noop}x"));
        }));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void queriesOnlyReturnTheCurrentTenantsRows() {
        List<User> visible = asMemberOf(acme, () -> userRepository.findAll());

        assertThat(visible).extracting(User::getOrganizationId).containsOnly(acme.getId());
        assertThat(visible).extracting(User::getId).contains(acmeUser.getId()).doesNotContain(globexUser.getId());
    }

    @Test
    void lookupByIdCannotReachAnotherTenantsRow() {
        assertThat(asMemberOf(acme, () -> userRepository.findById(globexUser.getId()))).isEmpty();
        assertThat(asMemberOf(acme, () -> userRepository.findById(acmeUser.getId()))).isPresent();
    }

    @Test
    void derivedQueriesByUniqueColumnsAreFilteredToo() {
        // Email is unique platform-wide, but a tenant still cannot see that another tenant's user exists.
        assertThat(asMemberOf(acme, () -> userRepository.existsByEmail(globexUser.getEmail()))).isFalse();
        assertThat(asMemberOf(acme, () -> userRepository.existsByEmail(acmeUser.getEmail()))).isTrue();
    }

    @Test
    void withoutATenantNothingIsVisible() {
        // Anonymous request or a background thread that forgot its tenant: fail closed.
        List<User> visible = transaction.execute(status -> userRepository.findAll());

        assertThat(visible).isEmpty();
    }

    @Test
    void rootScopeSeesEveryTenant() {
        List<User> visible = tenantContext.runAsRoot(() -> transaction.execute(status -> userRepository.findAll()));

        assertThat(visible).extracting(User::getId).contains(acmeUser.getId(), globexUser.getId());
    }

    @Test
    void aTenantCannotInsertRowsForAnotherTenant() {
        // An ORG_ADMIN of Acme trying to create a user inside Globex is refused by Hibernate itself.
        assertThatThrownBy(() -> asMemberOf(acme, () -> userRepository.saveAndFlush(
                new User(globex, "x-" + UUID.randomUUID() + "@globex.com", "X", "X", UserRole.RECRUITER, "{noop}x"))))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("tenant");
    }

    @Test
    void organizationsThemselvesAreNotTenantFiltered() {
        // The tenant ROOT entity is deliberately not tenant-scoped: its access is decided per endpoint.
        assertThat(asMemberOf(acme, () -> organizationRepository.findById(globex.getId()))).isPresent();
    }

    /** Runs the work in a fresh transaction while "logged in" as a member of the given organization. */
    private <T> T asMemberOf(Organization organization, Supplier<T> work) {
        AuthenticatedUser member = new AuthenticatedUser(UUID.randomUUID(), organization.getId(), "RECRUITER", Set.of());
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(member, null, List.of()));
        try {
            return transaction.execute(status -> work.get());
        } finally {
            SecurityContextHolder.clearContext();
        }
    }
}
