package com.talentOS.talentos.user.dto;

import java.time.Instant;
import java.util.UUID;

import com.talentOS.talentos.user.entity.UserRole;
import com.talentOS.talentos.user.entity.UserStatus;

/** Deliberately has no password hash, version or other internal fields. */
public record UserResponse(
        UUID id,
        UUID organizationId,
        String email,
        String firstName,
        String lastName,
        UserRole role,
        UserStatus status,
        /** false until the member clicks the link in their verification email; until then they cannot log in. */
        boolean emailVerified,
        Instant createdAt,
        Instant updatedAt
) {
}
