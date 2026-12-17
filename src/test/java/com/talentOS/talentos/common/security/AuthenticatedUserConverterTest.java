package com.talentOS.talentos.common.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

import com.talentOS.talentos.auth.security.DefaultRolePermissionResolver;

/** Unit test: no Spring context. The resolver is a plain object, so we construct the real one. */
class AuthenticatedUserConverterTest {

    private final AuthenticatedUserConverter converter = new AuthenticatedUserConverter(new DefaultRolePermissionResolver());

    @Test
    void grantsRoleAndItsPermissionsAsAuthorities() {
        UUID userId = UUID.randomUUID();
        UUID organizationId = UUID.randomUUID();

        AuthenticatedUserToken token = (AuthenticatedUserToken) converter.convert(jwt(userId.toString(), organizationId.toString(), "RECRUITER"));

        assertThat(token.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_RECRUITER", "USER_VIEW", "ORGANIZATION_VIEW", "JOB_VIEW", "JOB_MANAGE",
                        "CANDIDATE_VIEW", "CANDIDATE_MANAGE", "APPLICATION_VIEW", "APPLICATION_MANAGE");
        AuthenticatedUser principal = token.getPrincipal();
        assertThat(principal.userId()).isEqualTo(userId);
        assertThat(principal.organizationId()).isEqualTo(organizationId);
        assertThat(principal.hasPermission(Permission.USER_VIEW)).isTrue();
        assertThat(principal.hasPermission(Permission.USER_MANAGE)).isFalse();
    }

    @Test
    void platformRoleHasNoOrganization() {
        AuthenticatedUserToken token = (AuthenticatedUserToken) converter.convert(jwt(UUID.randomUUID().toString(), null, "SUPER_ADMIN"));

        assertThat(token.getPrincipal().organizationId()).isNull();
        assertThat(token.getAuthorities()).extracting(GrantedAuthority::getAuthority)
                .containsExactlyInAnyOrder("ROLE_SUPER_ADMIN", "PLATFORM_ORGANIZATION_MANAGE");
    }

    @Test
    void unknownRoleIsAnInvalidTokenNotAnEmptyPermissionSet() {
        assertThatThrownBy(() -> converter.convert(jwt(UUID.randomUUID().toString(), null, "GOD_MODE")))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    @Test
    void malformedSubjectIsAnInvalidToken() {
        assertThatThrownBy(() -> converter.convert(jwt("not-a-uuid", null, "RECRUITER")))
                .isInstanceOf(InvalidBearerTokenException.class);
    }

    private static Jwt jwt(String subject, String organizationId, String role) {
        Jwt.Builder builder = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject(subject)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .claim(AuthenticatedUser.ROLE_CLAIM, role);
        if (organizationId != null) {
            builder.claim(AuthenticatedUser.ORGANIZATION_CLAIM, organizationId);
        }
        return builder.build();
    }
}
