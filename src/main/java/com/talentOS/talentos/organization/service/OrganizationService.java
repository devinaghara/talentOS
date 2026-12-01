package com.talentOS.talentos.organization.service;

import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.ConflictException;
import com.talentOS.talentos.common.exception.ErrorCode;
import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.common.persistence.ConstraintViolations;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.organization.dto.CreateOrganizationRequest;
import com.talentOS.talentos.organization.dto.OrganizationResponse;
import com.talentOS.talentos.organization.dto.OrganizationSlugs;
import com.talentOS.talentos.organization.dto.UpdateOrganizationRequest;
import com.talentOS.talentos.organization.entity.Organization;
import com.talentOS.talentos.organization.entity.OrganizationStatus;
import com.talentOS.talentos.organization.mapper.OrganizationMapper;
import com.talentOS.talentos.organization.repository.OrganizationRepository;

/**
 * Organization use cases. Read-only transactions by default; methods that write opt in with @Transactional.
 * Soft-deleted organizations are invisible to every operation (they behave as 404).
 */
@Service
@Transactional(readOnly = true)
public class OrganizationService {

    private static final Set<String> SORTABLE_FIELDS = Set.of("name", "slug", "status", "createdAt", "updatedAt");

    private final OrganizationRepository organizationRepository;
    private final Clock clock;
    private final AuditService auditService;

    public OrganizationService(OrganizationRepository organizationRepository, Clock clock, AuditService auditService) {
        this.organizationRepository = organizationRepository;
        this.clock = clock;
        this.auditService = auditService;
    }

    @Transactional
    public OrganizationResponse create(CreateOrganizationRequest request) {
        // Self-invocation: createOrganization's own @Transactional is bypassed here (no proxy in between),
        // which is fine because this method already runs in a transaction.
        Organization organization = createOrganization(request.name(), request.slug());
        audit(AuditAction.ORGANIZATION_CREATED, organization, "slug=" + organization.getSlug());
        return OrganizationMapper.toResponse(organization);
    }

    /**
     * Returns the entity for other modules (registration) that need it inside THEIR transaction.
     * Propagation REQUIRED (default): joins the caller's transaction if one exists.
     */
    @Transactional
    public Organization createOrganization(String rawName, String requestedSlug) {
        String name = rawName.strip();
        String slug = resolveSlug(requestedSlug, name);

        // Fast, friendly check. Not sufficient alone: two concurrent requests can both pass it.
        if (organizationRepository.existsBySlug(slug)) {
            throw slugTaken(slug);
        }
        try {
            // saveAndFlush sends the INSERT now, so a unique-constraint violation surfaces here, not at commit.
            return organizationRepository.saveAndFlush(new Organization(name, slug));
        } catch (DataIntegrityViolationException ex) {
            // The database unique constraint is the real guarantee (handles the race above).
            if (ConstraintViolations.isViolationOf(ex, "uk_organizations_slug")) {
                throw slugTaken(slug);
            }
            throw ex;
        }
    }

    public OrganizationResponse get(UUID id) {
        return OrganizationMapper.toResponse(findVisible(id));
    }

    public PageResponse<OrganizationResponse> list(OrganizationStatus status, Pageable pageable) {
        validateSort(pageable.getSort());
        if (status == OrganizationStatus.DELETED) {
            throw new ApiException(ErrorCode.INVALID_PARAMETER, "Filtering by status DELETED is not supported");
        }

        Page<Organization> page = status == null
                ? organizationRepository.findAllByStatusNot(OrganizationStatus.DELETED, pageable)
                : organizationRepository.findAllByStatus(status, pageable);

        return PageResponse.from(page.map(OrganizationMapper::toResponse));
    }

    @Transactional
    public OrganizationResponse update(UUID id, UpdateOrganizationRequest request) {
        Organization organization = findVisible(id);
        String previousName = organization.getName();
        organization.rename(request.name().strip());
        audit(AuditAction.ORGANIZATION_RENAMED, organization, "name '" + previousName + "' -> '" + organization.getName() + "'");
        return flushAndMap(organization);
    }

    // ---- Tenant self-service: the organization always comes from the caller's token ---------

    public OrganizationResponse getCurrent(AuthenticatedUser actor) {
        return OrganizationMapper.toResponse(findVisible(requireTenant(actor)));
    }

    @Transactional
    public OrganizationResponse renameCurrent(AuthenticatedUser actor, UpdateOrganizationRequest request) {
        return update(requireTenant(actor), request);
    }

    // ---- Platform administration ---------------------------------------------------------

    @Transactional
    public OrganizationResponse suspend(UUID id) {
        Organization organization = findVisible(id);
        organization.suspend();
        audit(AuditAction.ORGANIZATION_SUSPENDED, organization, null);
        return flushAndMap(organization);
    }

    @Transactional
    public OrganizationResponse activate(UUID id) {
        Organization organization = findVisible(id);
        organization.activate();
        audit(AuditAction.ORGANIZATION_ACTIVATED, organization, null);
        return flushAndMap(organization);
    }

    @Transactional
    public void delete(UUID id) {
        Organization organization = findVisible(id);
        organization.markDeleted(Instant.now(clock));
        audit(AuditAction.ORGANIZATION_DELETED, organization, null);
    }

    /** Events about an organization belong to that organization's trail (also when platform staff act on it). */
    private void audit(AuditAction action, Organization organization, String details) {
        auditService.record(action, organization.getId(), AuditTarget.organization(organization.getId()), details);
    }

    // ---- helpers --------------------------------------------------------------------------

    /**
     * Defense in depth: permissions already keep platform roles (no organization) away from tenant
     * endpoints, but if that ever regressed we fail loudly with 403 instead of a NullPointerException.
     */
    private static UUID requireTenant(AuthenticatedUser actor) {
        if (actor.organizationId() == null) {
            throw new ApiException(ErrorCode.FORBIDDEN, "This operation requires an organization member");
        }
        return actor.organizationId();
    }

    private Organization findVisible(UUID id) {
        return organizationRepository.findByIdAndStatusNot(id, OrganizationStatus.DELETED)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", id));
    }

    /**
     * No save() call is needed: the entity is "managed", so Hibernate detects the change (dirty checking)
     * and issues the UPDATE on flush. We flush explicitly so @LastModifiedDate and @Version are already
     * updated in the response we return (otherwise they would only change at commit, after mapping).
     */
    private OrganizationResponse flushAndMap(Organization organization) {
        organizationRepository.flush();
        return OrganizationMapper.toResponse(organization);
    }

    private static String resolveSlug(String requestedSlug, String name) {
        if (requestedSlug != null && !requestedSlug.isBlank()) {
            return requestedSlug;
        }
        return OrganizationSlugs.fromName(name)
                .orElseThrow(() -> new ApiException(ErrorCode.BAD_REQUEST,
                        "Cannot generate a slug from this name. Please provide a slug."));
    }

    private static void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new ApiException(ErrorCode.INVALID_PARAMETER,
                        "Cannot sort by '%s'. Allowed: %s".formatted(order.getProperty(), String.join(", ", SORTABLE_FIELDS.stream().sorted().toList())));
            }
        }
    }

    private static ConflictException slugTaken(String slug) {
        return new ConflictException("Organization slug '%s' is already taken".formatted(slug));
    }
}
