package com.talentOS.talentos.organization.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.organization.entity.Organization;

public record CreateOrganizationRequest(

        @Schema(example = "Acme Corp")
        @NotBlank(message = "Name is required")
        @Size(max = Organization.NAME_MAX_LENGTH, message = "Name must be at most 150 characters")
        String name,

        @Schema(example = "acme-corp", description = "Optional. Generated from the name when omitted. Cannot be changed later.")
        @Size(min = Organization.SLUG_MIN_LENGTH, max = Organization.SLUG_MAX_LENGTH,
                message = "Slug must be between 2 and 63 characters")
        @Pattern(regexp = OrganizationSlugs.PATTERN,
                message = "Slug may contain only lowercase letters, digits and single hyphens, and cannot start or end with a hyphen")
        String slug
) {
}
