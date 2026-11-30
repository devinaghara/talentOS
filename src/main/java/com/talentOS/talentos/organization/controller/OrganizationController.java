package com.talentOS.talentos.organization.controller;

import java.net.URI;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.RequiresPermission;
import com.talentOS.talentos.organization.dto.CreateOrganizationRequest;
import com.talentOS.talentos.organization.dto.OrganizationResponse;
import com.talentOS.talentos.organization.dto.UpdateOrganizationRequest;
import com.talentOS.talentos.organization.entity.OrganizationStatus;
import com.talentOS.talentos.organization.service.OrganizationService;

/**
 * HTTP layer only: parse and validate input, call the service, choose status codes.
 * No business rules live here.
 *
 * <p>Platform administration of ALL tenants: every endpoint requires PLATFORM_ORGANIZATION_MANAGE
 * (class-level annotation = applies to every method). Tenants manage their own organization through
 * CurrentOrganizationController instead. Self-service creation happens via POST /auth/register.
 */
@Tag(name = "Organizations (platform)", description = "Tenant management for platform staff. Requires PLATFORM_ORGANIZATION_MANAGE.")
@RequiresPermission(Permission.PLATFORM_ORGANIZATION_MANAGE)
@RestController
@RequestMapping("/api/v1/organizations")
public class OrganizationController {

    private final OrganizationService organizationService;

    public OrganizationController(OrganizationService organizationService) {
        this.organizationService = organizationService;
    }

    @Operation(summary = "Create an organization", description = "If slug is omitted it is generated from the name.")
    @ApiResponse(responseCode = "201", description = "Created; Location header points to the new organization")
    @ApiResponse(responseCode = "400", description = "Validation failed", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Slug already taken", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping
    public ResponseEntity<OrganizationResponse> create(@Valid @RequestBody CreateOrganizationRequest request) {
        OrganizationResponse created = organizationService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Get an organization by id")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "Not found (or deleted)", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/{id}")
    public OrganizationResponse get(@PathVariable UUID id) {
        return organizationService.get(id);
    }

    @Operation(summary = "List organizations", description = "Paginated. Sortable by name, slug, status, createdAt, updatedAt. Deleted organizations are never listed.")
    @GetMapping
    public PageResponse<OrganizationResponse> list(
            @Parameter(description = "Filter by status (ACTIVE or SUSPENDED)")
            @RequestParam(required = false) OrganizationStatus status,
            @ParameterObject
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return organizationService.list(status, pageable);
    }

    @Operation(summary = "Rename an organization", description = "Slug cannot be changed.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "404", description = "Not found (or deleted)", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PutMapping("/{id}")
    public OrganizationResponse update(@PathVariable UUID id, @Valid @RequestBody UpdateOrganizationRequest request) {
        return organizationService.update(id, request);
    }

    @Operation(summary = "Suspend an active organization")
    @ApiResponse(responseCode = "200", description = "Suspended")
    @ApiResponse(responseCode = "422", description = "Organization is not active", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/suspend")
    public OrganizationResponse suspend(@PathVariable UUID id) {
        return organizationService.suspend(id);
    }

    @Operation(summary = "Re-activate a suspended organization")
    @ApiResponse(responseCode = "200", description = "Activated")
    @ApiResponse(responseCode = "422", description = "Organization is not suspended", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/activate")
    public OrganizationResponse activate(@PathVariable UUID id) {
        return organizationService.activate(id);
    }

    @Operation(summary = "Delete an organization (soft delete)", description = "Data is retained; the organization disappears from the API and its slug stays reserved.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "404", description = "Not found (or already deleted)", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        organizationService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
