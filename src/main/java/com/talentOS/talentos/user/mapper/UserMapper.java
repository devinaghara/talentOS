package com.talentOS.talentos.user.mapper;

import com.talentOS.talentos.user.dto.UserResponse;
import com.talentOS.talentos.user.entity.User;

public final class UserMapper {

    private UserMapper() {
    }

    /**
     * user.getOrganization().getId() does NOT trigger a query: the lazy proxy already knows its id
     * (it came from the organization_id column). Only accessing other fields would load it.
     */
    public static UserResponse toResponse(User user) {
        return new UserResponse(
                user.getId(),
                user.getOrganization().getId(),
                user.getEmail(),
                user.getFirstName(),
                user.getLastName(),
                user.getRole(),
                user.getStatus(),
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}
