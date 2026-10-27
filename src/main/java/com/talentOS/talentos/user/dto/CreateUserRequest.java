package com.talentOS.talentos.user.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.user.UserCredentialRules;
import com.talentOS.talentos.user.entity.User;
import com.talentOS.talentos.user.entity.UserRole;

/**
 * ORG_ADMIN adds a member to their own organization. The organization is NOT part of the request:
 * it is always taken from the admin's access token.
 *
 * <p>Temporary: the admin sets an initial password. Once email delivery exists this becomes an
 * invitation link where the new user chooses their own password.
 */
public record CreateUserRequest(

        @Schema(example = "riya.sharma@acme.com")
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid email address")
        @Size(max = User.EMAIL_MAX_LENGTH, message = "Email must be at most 254 characters")
        String email,

        @Schema(example = "Riya")
        @NotBlank(message = "First name is required")
        @Size(max = User.NAME_MAX_LENGTH, message = "First name must be at most 100 characters")
        String firstName,

        @Schema(example = "Sharma")
        @NotBlank(message = "Last name is required")
        @Size(max = User.NAME_MAX_LENGTH, message = "Last name must be at most 100 characters")
        String lastName,

        @Schema(example = "RECRUITER")
        @NotNull(message = "Role is required")
        UserRole role,

        @Schema(example = "correct-horse-battery", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank(message = "Password is required")
        @Size(min = UserCredentialRules.PASSWORD_MIN_LENGTH, max = UserCredentialRules.PASSWORD_MAX_BYTES,
                message = "Password must be between 8 and 72 characters")
        String password
) {

    /** Records generate toString() with every field — override so the password can never be logged. */
    @Override
    public String toString() {
        return "CreateUserRequest[email=%s, role=%s, password=***]".formatted(email, role);
    }
}
