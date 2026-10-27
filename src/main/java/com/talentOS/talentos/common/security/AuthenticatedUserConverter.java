package com.talentOS.talentos.common.security;

import java.util.List;
import java.util.UUID;

import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

/**
 * Runs after the JWT signature and expiry are verified: turns the token's claims into our principal.
 * "role": "ORG_ADMIN" becomes the authority "ROLE_ORG_ADMIN", which hasRole("ORG_ADMIN") checks.
 */
@Component
public class AuthenticatedUserConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String role = jwt.getClaimAsString(AuthenticatedUser.ROLE_CLAIM);
        if (role == null || role.isBlank()) {
            throw new InvalidBearerTokenException("Token has no role");
        }
        try {
            UUID userId = UUID.fromString(jwt.getSubject());
            String organization = jwt.getClaimAsString(AuthenticatedUser.ORGANIZATION_CLAIM);
            UUID organizationId = organization == null ? null : UUID.fromString(organization);

            AuthenticatedUser principal = new AuthenticatedUser(userId, organizationId, role);
            return new AuthenticatedUserToken(principal, jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
        } catch (IllegalArgumentException | NullPointerException ex) {
            // Signed by us but structurally wrong: still reject as an invalid token (401), never a 500.
            throw new InvalidBearerTokenException("Token has invalid claims");
        }
    }
}
