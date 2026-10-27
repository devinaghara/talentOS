package com.talentOS.talentos.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.organization.dto.OrganizationSlugs;
import com.talentOS.talentos.organization.entity.Organization;
import com.talentOS.talentos.user.UserCredentialRules;
import com.talentOS.talentos.user.entity.User;

/** Self-service sign-up: creates a new organization and its first user (ORG_ADMIN) atomically. */
public record RegisterRequest(

        @Schema(example = "Acme Corp")
        @NotBlank(message = "Organization name is required")
        @Size(max = Organization.NAME_MAX_LENGTH, message = "Organization name must be at most 150 characters")
        String organizationName,

        @Schema(example = "acme-corp", description = "Optional; generated from the organization name when omitted")
        @Size(min = Organization.SLUG_MIN_LENGTH, max = Organization.SLUG_MAX_LENGTH,
                message = "Organization slug must be between 2 and 63 characters")
        @Pattern(regexp = OrganizationSlugs.PATTERN,
                message = "Organization slug may contain only lowercase letters, digits and single hyphens")
        String organizationSlug,

        @Schema(example = "Asha")
        @NotBlank(message = "First name is required")
        @Size(max = User.NAME_MAX_LENGTH, message = "First name must be at most 100 characters")
        String firstName,

        @Schema(example = "Verma")
        @NotBlank(message = "Last name is required")
        @Size(max = User.NAME_MAX_LENGTH, message = "Last name must be at most 100 characters")
        String lastName,

        @Schema(example = "asha@acme.com")
        @NotBlank(message = "Email is required")
        @Email(message = "Email must be a valid email address")
        @Size(max = User.EMAIL_MAX_LENGTH, message = "Email must be at most 254 characters")
        String email,

        @Schema(example = "correct-horse-battery", accessMode = Schema.AccessMode.WRITE_ONLY)
        @NotBlank(message = "Password is required")
        @Size(min = UserCredentialRules.PASSWORD_MIN_LENGTH, max = UserCredentialRules.PASSWORD_MAX_BYTES,
                message = "Password must be between 8 and 72 characters")
        String password
) {

    @Override
    public String toString() {
        return "RegisterRequest[organizationName=%s, email=%s, password=***]".formatted(organizationName, email);
    }
}
