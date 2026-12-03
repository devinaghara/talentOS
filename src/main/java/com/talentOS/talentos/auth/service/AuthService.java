package com.talentOS.talentos.auth.service;

import java.util.List;
import java.util.Optional;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.entity.AuditTarget;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.auth.dto.AuthResponse;
import com.talentOS.talentos.auth.dto.CurrentUserResponse;
import com.talentOS.talentos.auth.dto.LoginRequest;
import com.talentOS.talentos.auth.dto.RegisterRequest;
import com.talentOS.talentos.auth.dto.RegistrationResponse;
import com.talentOS.talentos.auth.security.TalentosUserDetails;
import com.talentOS.talentos.auth.service.AccessTokenService.IssuedAccessToken;
import com.talentOS.talentos.auth.service.RefreshTokenService.IssuedRefreshToken;
import com.talentOS.talentos.auth.service.RefreshTokenService.RotatedSession;
import com.talentOS.talentos.common.exception.ApiException;
import com.talentOS.talentos.common.exception.ErrorCode;
import com.talentOS.talentos.common.exception.ResourceNotFoundException;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.organization.entity.Organization;
import com.talentOS.talentos.organization.service.OrganizationService;
import com.talentOS.talentos.user.UserCredentialRules;
import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.repository.UserRepository;
import com.talentOS.talentos.user.service.UserService;

@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String TOKEN_TYPE = "Bearer";

    private final OrganizationService organizationService;
    private final UserService userService;
    private final UserRepository userRepository;
    private final AuthenticationManager authenticationManager;
    private final AccessTokenService accessTokenService;
    private final RefreshTokenService refreshTokenService;
    private final AuditService auditService;

    public AuthService(OrganizationService organizationService,
                       UserService userService,
                       UserRepository userRepository,
                       AuthenticationManager authenticationManager,
                       AccessTokenService accessTokenService,
                       RefreshTokenService refreshTokenService,
                       AuditService auditService) {
        this.organizationService = organizationService;
        this.userService = userService;
        this.userRepository = userRepository;
        this.authenticationManager = authenticationManager;
        this.accessTokenService = accessTokenService;
        this.refreshTokenService = refreshTokenService;
        this.auditService = auditService;
    }

    /**
     * ONE transaction for organization + owner + verification token. If any step fails (e.g. email already
     * taken after the organization row was inserted) everything rolls back: no orphan organization, and
     * no email is sent (it goes out only after commit).
     *
     * <p>No tokens are returned: the owner must first verify their email, then log in.
     */
    @Transactional
    public RegistrationResponse register(RegisterRequest request) {
        Organization organization = organizationService.createOrganization(request.organizationName(), request.organizationSlug());
        User owner = userService.createOrganizationOwner(organization, request.email(),
                request.firstName(), request.lastName(), request.password());
        log.info("Registered organization {} with owner {}", organization.getId(), owner.getId());
        auditService.recordAs(owner.getId(), AuditAction.ORGANIZATION_REGISTERED, organization.getId(),
                AuditTarget.organization(organization.getId()), "slug=" + organization.getSlug());
        return RegistrationResponse.verificationPending(owner.getEmail());
    }

    @Transactional
    public AuthResponse login(LoginRequest request) {
        Authentication authentication;
        try {
            authentication = authenticationManager.authenticate(UsernamePasswordAuthenticationToken.unauthenticated(
                    UserCredentialRules.normalizeEmail(request.email()), request.password()));
        } catch (AuthenticationException ex) {
            // Wrong password, unknown email, disabled user, suspended org: same answer for all.
            log.info("Login failed: {}", ex.getClass().getSimpleName());
            auditFailedLogin(request.email(), ex);
            throw new ApiException(ErrorCode.UNAUTHORIZED, "Invalid email or password");
        }

        TalentosUserDetails principal = (TalentosUserDetails) authentication.getPrincipal();
        if (!principal.emailVerified()) {
            // Checked only now, after the password was proven: telling the real owner "verify first"
            // reveals nothing an attacker without the password could learn.
            auditService.recordFailure(null, AuditAction.LOGIN_FAILED, principal.organizationId(),
                    AuditTarget.user(principal.userId()), "reason=EmailNotVerified");
            throw new ApiException(ErrorCode.EMAIL_NOT_VERIFIED, ErrorCode.EMAIL_NOT_VERIFIED.defaultMessage());
        }
        // Proxy only (no SELECT): the refresh token row just needs the user's id as foreign key.
        User user = userRepository.getReferenceById(principal.userId());
        IssuedAccessToken accessToken = accessTokenService.issue(principal.userId(), principal.organizationId(), principal.role());
        IssuedRefreshToken refreshToken = refreshTokenService.issueForNewSession(user);
        log.info("User {} logged in", principal.userId());
        auditService.recordAs(principal.userId(), AuditAction.LOGIN_SUCCEEDED, principal.organizationId(),
                AuditTarget.user(principal.userId()), null);
        return toResponse(accessToken, refreshToken);
    }

    /** Not @Transactional itself: RefreshTokenService.rotate is the transaction boundary (see its noRollbackFor). */
    public AuthResponse refresh(String rawRefreshToken) {
        RotatedSession session = refreshTokenService.rotate(rawRefreshToken);
        IssuedAccessToken accessToken = accessTokenService.issue(session.userId(), session.organizationId(), session.role());
        return toResponse(accessToken, session.refreshToken());
    }

    public void logout(String rawRefreshToken) {
        refreshTokenService.revokeSession(rawRefreshToken);
    }

    @Transactional(readOnly = true)
    public CurrentUserResponse currentUser(AuthenticatedUser actor) {
        User user = userRepository.findByIdWithOrganization(actor.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User", actor.userId()));
        Organization organization = user.getOrganization();
        // The token's effective permissions (what the API will actually allow for this token),
        // sorted so the JSON is stable. After a role change they update on the next refresh.
        List<Permission> permissions = actor.permissions().stream().sorted().toList();
        return new CurrentUserResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(),
                user.getRole(), user.getStatus(), permissions,
                new CurrentUserResponse.OrganizationSummary(organization.getId(), organization.getName(),
                        organization.getSlug(), organization.getStatus()));
    }

    // ---- helpers --------------------------------------------------------------------------

    /**
     * The login transaction is about to roll back, so the entry is written in its own transaction.
     * If the email belongs to a user, the event is attributed to that user's organization, so its
     * ORG_ADMIN can see attacks on their members. The attempted email itself is never stored.
     */
    private void auditFailedLogin(String rawEmail, AuthenticationException ex) {
        Optional<User> target = userRepository.findByEmailWithOrganization(UserCredentialRules.normalizeEmail(rawEmail));
        auditService.recordFailure(null, AuditAction.LOGIN_FAILED,
                target.map(User::getOrganizationId).orElse(null),
                target.map(user -> AuditTarget.user(user.getId())).orElse(null),
                "reason=" + ex.getClass().getSimpleName());
    }

    private AuthResponse toResponse(IssuedAccessToken accessToken, IssuedRefreshToken refreshToken) {
        return new AuthResponse(accessToken.value(), TOKEN_TYPE, accessToken.expiresInSeconds(),
                refreshToken.value(), refreshToken.expiresAt());
    }
}
