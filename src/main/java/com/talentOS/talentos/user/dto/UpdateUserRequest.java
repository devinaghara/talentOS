package com.talentOS.talentos.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.entity.UserRole;

/** Email (login identity) and password are not changed here; they get dedicated flows later. */
public record UpdateUserRequest(

        @Schema(example = "Riya")
        @NotBlank(message = "First name is required")
        @Size(max = User.NAME_MAX_LENGTH, message = "First name must be at most 100 characters")
        String firstName,

        @Schema(example = "Sharma")
        @NotBlank(message = "Last name is required")
        @Size(max = User.NAME_MAX_LENGTH, message = "Last name must be at most 100 characters")
        String lastName,

        @Schema(example = "HIRING_MANAGER")
        @NotNull(message = "Role is required")
        UserRole role
) {
}
