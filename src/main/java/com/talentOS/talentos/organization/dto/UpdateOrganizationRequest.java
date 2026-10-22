package com.talentOS.talentos.organization.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.talentOS.talentos.organization.entity.Organization;

/** Only the name is editable. Slug is immutable; status changes have dedicated endpoints. */
public record UpdateOrganizationRequest(

        @Schema(example = "Acme Corporation")
        @NotBlank(message = "Name is required")
        @Size(max = Organization.NAME_MAX_LENGTH, message = "Name must be at most 150 characters")
        String name
) {
}
