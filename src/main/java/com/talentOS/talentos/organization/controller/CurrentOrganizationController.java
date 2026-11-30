package com.talentOS.talentos.organization.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.RequiresPermission;
import com.talentOS.talentos.organization.dto.OrganizationResponse;
import com.talentOS.talentos.organization.dto.UpdateOrganizationRequest;
import com.talentOS.talentos.organization.service.OrganizationService;

/**
 * The caller's OWN organization. Same resource as the platform endpoints, different permission:
 * ORGANIZATION_VIEW / ORGANIZATION_MANAGE are tenant permissions, scoped to the token's organization.
 *
 * <p>"/current" is a literal path segment, so Spring matches it before the platform controller's
 * "/{id}" pattern (more specific mappings win), and "current" is never parsed as a UUID.
 */
@Tag(name = "My organization", description = "View (ORGANIZATION_VIEW) and rename (ORGANIZATION_MANAGE) your own organization")
@RestController
@RequestMapping("/api/v1/organizations/current")
public class CurrentOrganizationController {

    private final OrganizationService organizationService;

    public CurrentOrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @RequiresPermission(Permission.ORGANIZATION_VIEW)
    @Operation(summary = "Get my organization")
    @ApiResponse(responseCode = "200", description = "Your organization")
    @GetMapping
    public OrganizationResponse get(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser) {
        return organizationService.getCurrent(currentUser);
    }

    @RequiresPermission(Permission.ORGANIZATION_MANAGE)
    @Operation(summary = "Rename my organization", description = "The slug cannot be changed.")
    @ApiResponse(responseCode = "200", description = "Renamed")
    @ApiResponse(responseCode = "400", description = "Validation failed (one entry per invalid field)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PutMapping
    public OrganizationResponse rename(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                       @Valid @RequestBody UpdateOrganizationRequest request) {
        return organizationService.renameCurrent(currentUser, request);
    }
}
