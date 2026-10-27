package com.talentOS.talentos.auth.service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.JwtProperties;

/**
 * Mints short-lived access tokens (signed JWTs).
 *
 * <p>A JWT is only base64-encoded, NOT encrypted: anyone holding it can read the claims.
 * So it carries ids and the role only, never personal or secret data.
 */
@Service
public class AccessTokenService {

    private final JwtEncoder jwtEncoder;
    private final JwtProperties properties;
    private final Clock clock;

    public AccessTokenService(JwtEncoder jwtEncoder, JwtProperties properties, Clock clock) {
        this.jwtEncoder = jwtEncoder;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedAccessToken issue(UUID userId, UUID organizationId, String role) {
        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(properties.accessTokenTtl());

        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(properties.issuer())
                .subject(userId.toString())
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString()) // "jti": unique token id, useful for audit / future deny-lists
                .claim(AuthenticatedUser.ROLE_CLAIM, role);
        if (organizationId != null) {
            claims.claim(AuthenticatedUser.ORGANIZATION_CLAIM, organizationId.toString());
        }

        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = jwtEncoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
        return new IssuedAccessToken(token, now, expiresAt);
    }

    public record IssuedAccessToken(String value, Instant issuedAt, Instant expiresAt) {

        /** Lifetime in seconds (exp - iat). Not "exp - now": that drifts by however long the request took. */
        public long expiresInSeconds() {
            return Duration.between(issuedAt, expiresAt).toSeconds();
        }

        @Override
        public String toString() {
            return "IssuedAccessToken[expiresAt=%s, value=***]".formatted(expiresAt);
        }
    }
}
