package com.talentOS.talentos.organization.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;

import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.ConflictException;
import com.talentOS.talentos.common.exception.ErrorCode;
import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.organization.dto.CreateOrganizationRequest;
import com.talentOS.talentos.organization.entity.Organization;
import com.talentOS.talentos.organization.entity.OrganizationStatus;
import com.talentOS.talentos.organization.repository.OrganizationRepository;

/**
 * Service logic in isolation (repository mocked). Covers branches that are hard to trigger
 * end-to-end, such as the concurrent-insert race on the slug.
 */
@ExtendWith(MockitoExtension.class)
class OrganizationServiceTest {

    @Mock
    private OrganizationRepository repository;

    @Mock
    private AuditService auditService;

    private OrganizationService service;

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-10-14T10:00:00Z"), ZoneOffset.UTC);
        service = new OrganizationService(repository, clock, auditService);
    }

    @Test
    void generatesSlugFromNameWhenNotProvided() {
        when(repository.existsBySlug("acme-corp")).thenReturn(false);
        when(repository.saveAndFlush(any(Organization.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var response = service.create(new CreateOrganizationRequest("  Acme Corp ", null));

        assertThat(response.name()).isEqualTo("Acme Corp");
        assertThat(response.slug()).isEqualTo("acme-corp");
        assertThat(response.status()).isEqualTo(OrganizationStatus.ACTIVE);
    }

    @Test
    void rejectsTakenSlugWithoutInserting() {
        when(repository.existsBySlug("acme")).thenReturn(true);

        assertThatThrownBy(() -> service.create(new CreateOrganizationRequest("Acme", "acme")))
                .isInstanceOf(ConflictException.class)
                .hasMessage("Organization slug 'acme' is already taken");
        verify(repository, never()).saveAndFlush(any());
    }

    @Test
    void concurrentInsertOfSameSlugBecomesConflict() {
        // Both requests passed existsBySlug; the database unique constraint rejects the second INSERT.
        when(repository.existsBySlug("acme")).thenReturn(false);
        when(repository.saveAndFlush(any(Organization.class))).thenThrow(violationOf("uk_organizations_slug"));

        assertThatThrownBy(() -> service.create(new CreateOrganizationRequest("Acme", "acme")))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void otherIntegrityViolationsAreNotReportedAsDuplicates() {
        // e.g. a NOT NULL or foreign-key violation: a bug, not "slug taken". It must surface unchanged.
        when(repository.existsBySlug("acme")).thenReturn(false);
        when(repository.saveAndFlush(any(Organization.class))).thenThrow(violationOf("some_other_constraint"));

        assertThatThrownBy(() -> service.create(new CreateOrganizationRequest("Acme", "acme")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    /** Shaped like the real thing: Spring's exception wrapping Hibernate's, which names the constraint. */
    private static DataIntegrityViolationException violationOf(String constraint) {
        return new DataIntegrityViolationException("could not execute statement",
                new ConstraintViolationException("duplicate key", new SQLException("23505"), constraint));
    }

    @Test
    void nameWithoutUsableCharactersRequiresExplicitSlug() {
        assertThatThrownBy(() -> service.create(new CreateOrganizationRequest("!!!", null)))
                .isInstanceOf(ApiException.class)
                .extracting(ex -> ((ApiException) ex).getErrorCode())
                .isEqualTo(ErrorCode.BAD_REQUEST);
    }

    @Test
    void deletedOrganizationIsNotFound() {
        UUID id = UUID.randomUUID();
        when(repository.findByIdAndStatusNot(id, OrganizationStatus.DELETED)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(id))
                .isInstanceOf(ResourceNotFoundException.class)
                .hasMessage("Organization with id '%s' was not found".formatted(id));
    }

    @Test
    void rejectsSortingByNonWhitelistedField() {
        var pageable = PageRequest.of(0, 20, Sort.by("deletedAt"));

        assertThatThrownBy(() -> service.list(null, pageable))
                .isInstanceOf(ApiException.class)
                .hasMessageStartingWith("Cannot sort by 'deletedAt'");
    }

    @Test
    void rejectsFilteringByDeletedStatus() {
        assertThatThrownBy(() -> service.list(OrganizationStatus.DELETED, PageRequest.of(0, 20)))
                .isInstanceOf(ApiException.class)
                .hasMessage("Filtering by status DELETED is not supported");
    }
}
