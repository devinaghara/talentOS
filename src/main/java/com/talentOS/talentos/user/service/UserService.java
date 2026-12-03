package com.talentOS.talentos.user.service;

import java.util.Set;
import java.util.UUID;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.BusinessRuleException;
import com.talentOS.talentos.common.exception.ConflictException;
import com.talentOS.talentos.common.exception.ErrorCode;
import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.common.persistence.ConstraintViolations;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.organization.entity.Organization;
import com.talentOS.talentos.organization.repository.OrganizationRepository;
import com.talentOS.talentos.user.UserCredentialRules;
import com.talentOS.talentos.user.dto.CreateUserRequest;
import com.talentOS.talentos.user.dto.UpdateUserRequest;
import com.talentOS.talentos.user.dto.UserResponse;
import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.entity.UserRole;
import com.talentOS.talentos.user.entity.UserStatus;
import com.talentOS.talentos.user.event.UserCreatedEvent;
import com.talentOS.talentos.user.event.UserDisabledEvent;
import com.talentOS.talentos.user.mapper.UserMapper;
import com.talentOS.talentos.user.repository.UserRepository;

/**
 * User management inside the caller's organization.
 *
 * <p>Tenant isolation: every query is scoped by {@code actor.organizationId()} from the access token.
 * A user id from another organization is indistinguishable from a non-existent one (404).
 */
@Service
@Transactional(readOnly = true)
public class UserService {

    private static final Set<String> SORTABLE_FIELDS =
            Set.of("email", "firstName", "lastName", "role", "status", "createdAt", "updatedAt");

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;
    private final AuditService auditService;

    public UserService(UserRepository userRepository,
                       OrganizationRepository organizationRepository,
                       PasswordEncoder passwordEncoder,
                       ApplicationEventPublisher eventPublisher,
                       AuditService auditService) {
        this.userRepository = userRepository;
        this.organizationRepository = organizationRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
        this.auditService = auditService;
    }

    /** Used by registration: the first user of a brand-new organization is its ORG_ADMIN. */
    @Transactional
    public User createOrganizationOwner(Organization organization, String email, String firstName,
                                        String lastName, String rawPassword) {
        return createUser(organization, email, firstName, lastName, UserRole.ORG_ADMIN, rawPassword);
    }

    @Transactional
    public UserResponse create(AuthenticatedUser actor, CreateUserRequest request) {
        // getReferenceById: a proxy with only the id, no SELECT. Enough to set the foreign key.
        Organization organization = organizationRepository.getReferenceById(actor.organizationId());
        User user = createUser(organization, request.email(), request.firstName(), request.lastName(),
                request.role(), request.password());
        auditService.record(AuditAction.USER_CREATED, actor.organizationId(), AuditTarget.user(user.getId()),
                "role=" + user.getRole());
        return UserMapper.toResponse(user);
    }

    public PageResponse<UserResponse> list(AuthenticatedUser actor, Pageable pageable) {
        validateSort(pageable.getSort());
        return PageResponse.from(
                userRepository.findAllByOrganizationId(actor.organizationId(), pageable).map(UserMapper::toResponse));
    }

    public UserResponse get(AuthenticatedUser actor, UUID userId) {
        return UserMapper.toResponse(findInOrganization(actor, userId));
    }

    @Transactional
    public UserResponse update(AuthenticatedUser actor, UUID userId, UpdateUserRequest request) {
        User user = findInOrganization(actor, userId);
        if (user.getRole() == UserRole.ORG_ADMIN && request.role() != UserRole.ORG_ADMIN) {
            requireAnotherActiveAdmin(user);
        }
        UserRole previousRole = user.getRole();
        user.rename(request.firstName().strip(), request.lastName().strip());
        user.changeRole(request.role());
        userRepository.flush();
        // Role changes are the security-relevant part; record old → new explicitly.
        String details = previousRole == request.role() ? "name updated" : "role " + previousRole + " -> " + request.role();
        auditService.record(AuditAction.USER_UPDATED, actor.organizationId(), AuditTarget.user(user.getId()), details);
        return UserMapper.toResponse(user);
    }

    @Transactional
    public UserResponse disable(AuthenticatedUser actor, UUID userId) {
        User user = findInOrganization(actor, userId);
        if (user.getId().equals(actor.userId())) {
            throw new BusinessRuleException("You cannot disable your own account");
        }
        if (user.isActiveOrgAdmin()) {
            requireAnotherActiveAdmin(user);
        }
        user.disable();
        // Synchronous, same transaction: listeners revoke the user's refresh tokens before we commit.
        eventPublisher.publishEvent(new UserDisabledEvent(user.getId()));
        userRepository.flush();
        auditService.record(AuditAction.USER_DISABLED, actor.organizationId(), AuditTarget.user(user.getId()), null);
        return UserMapper.toResponse(user);
    }

    @Transactional
    public UserResponse enable(AuthenticatedUser actor, UUID userId) {
        User user = findInOrganization(actor, userId);
        user.enable();
        userRepository.flush();
        auditService.record(AuditAction.USER_ENABLED, actor.organizationId(), AuditTarget.user(user.getId()), null);
        return UserMapper.toResponse(user);
    }

    // ---- helpers --------------------------------------------------------------------------

    private User createUser(Organization organization, String rawEmail, String firstName, String lastName,
                            UserRole role, String rawPassword) {
        String email = UserCredentialRules.normalizeEmail(rawEmail);
        UserCredentialRules.requireValidPassword(rawPassword);

        if (userRepository.existsByEmail(email)) {
            throw emailTaken();
        }
        User user = new User(organization, email, firstName.strip(), lastName.strip(), role,
                passwordEncoder.encode(rawPassword)); // the raw password is never stored or logged
        User saved;
        try {
            saved = userRepository.saveAndFlush(user);
        } catch (DataIntegrityViolationException ex) {
            if (ConstraintViolations.isViolationOf(ex, "uk_users_email")) {
                throw emailTaken(); // concurrent registration with the same email: DB unique constraint wins
            }
            throw ex; // anything else is a bug, not a duplicate: let it surface as a 500 and be logged
        }
        // Synchronous, same transaction: the verification token row commits (or rolls back) with the user.
        eventPublisher.publishEvent(new UserCreatedEvent(saved.getId()));
        return saved;
    }

    private User findInOrganization(AuthenticatedUser actor, UUID userId) {
        return userRepository.findByIdAndOrganizationId(userId, actor.organizationId())
                .orElseThrow(() -> new ResourceNotFoundException("User", userId));
    }

    /**
     * Business rule: an organization must always keep at least one active ORG_ADMIN.
     *
     * <p>Check-then-act is racy: two admins demoting each other at the same instant would both count 2
     * and both succeed, leaving zero. Locking the organization row first serializes these transactions
     * per tenant: the second one waits, then counts the already-committed result (1) and is rejected.
     */
    private void requireAnotherActiveAdmin(User admin) {
        UUID organizationId = admin.getOrganizationId();
        organizationRepository.findByIdForUpdate(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId));
        long activeAdmins = userRepository.countByOrganizationIdAndRoleAndStatus(
                organizationId, UserRole.ORG_ADMIN, UserStatus.ACTIVE);
        if (activeAdmins <= 1) {
            throw new BusinessRuleException("An organization must keep at least one active ORG_ADMIN");
        }
    }

    private static void validateSort(Sort sort) {
        for (Sort.Order order : sort) {
            if (!SORTABLE_FIELDS.contains(order.getProperty())) {
                throw new ApiException(ErrorCode.INVALID_PARAMETER,
                        "Cannot sort by '%s'. Allowed: %s".formatted(order.getProperty(),
                                String.join(", ", SORTABLE_FIELDS.stream().sorted().toList())));
            }
        }
    }

    private static ConflictException emailTaken() {
        return new ConflictException("A user with this email already exists");
    }
}
