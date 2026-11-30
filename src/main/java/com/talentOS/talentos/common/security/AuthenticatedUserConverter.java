package com.talentOS.talentos.common.security;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

/**
 * Runs after the JWT signature and expiry are verified: turns the token's claims into our principal.
 *
 * <p>Authorities granted for {"role": "ORG_ADMIN"}:
 * <pre>
 *   ROLE_ORG_ADMIN                                   ← the role itself (rarely checked directly)
 *   USER_VIEW, USER_MANAGE, ORGANIZATION_VIEW, ...   ← its permissions; what @RequiresPermission checks
 * </pre>
 * Permissions are looked up from the role HERE, per request, instead of being written into the token:
 * tokens stay small, and a changed role → permission matrix applies to every token on the next deploy.
 *
 * <p>Deliberately NOT a Spring bean: Spring MVC auto-registers every {@code Converter} bean as a
 * request-parameter type converter (and web test slices load them). This one is only for the resource
 * server, so SecurityConfig creates it directly.
 */
public class AuthenticatedUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    private final RolePermissionResolver rolePermissionResolver;

    public AuthenticatedUserConverter(RolePermissionResolver rolePermissionResolver) {
        this.rolePermissionResolver = rolePermissionResolver;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String role = jwt.getClaimAsString(AuthenticatedUser.ROLE_CLAIM);
        if (role == null || role.isBlank()) {
            throw new InvalidBearerTokenException("Token has no role");
        }
        // Unknown role (e.g. renamed/removed in a newer release): fail closed, never "no permissions but authenticated".
        Set<Permission> permissions = rolePermissionResolver.permissionsFor(role)
                .orElseThrow(() -> new InvalidBearerTokenException("Token has an unknown role"));
        try {
            UUID userId = UUID.fromString(jwt.getSubject());
            String organization = jwt.getClaimAsString(AuthenticatedUser.ORGANIZATION_CLAIM);
            UUID organizationId = organization == null ? null : UUID.fromString(organization);

            AuthenticatedUser principal = new AuthenticatedUser(userId, organizationId, role, permissions);
            return new AuthenticatedUserToken(principal, jwt, authorities(role, permissions));
        } catch (IllegalArgumentException | NullPointerException ex) {
            // Signed by us but structurally wrong: still reject as an invalid token (401), never a 500.
            throw new InvalidBearerTokenException("Token has invalid claims");
        }
    }

    private static List<GrantedAuthority> authorities(String role, Set<Permission> permissions) {
        List<GrantedAuthority> authorities = new ArrayList<>(permissions.size() + 1);
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        permissions.forEach(permission -> authorities.add(new SimpleGrantedAuthority(permission.name())));
        return authorities;
    }
}
