package com.talentOS.talentos.user.mapper;

import com.talentOS.talentos.user.dto.UserResponse;
import com.talentOS.talentos.user.entity.User;

public final class UserMapper {

    private UserMapper() {
    }

    /** organizationId is a plain column on the user row: reading it never loads the organization. */
    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getOrganizationId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getRole(),
                user.getStatus(),
                user.isEmailVerified(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}
