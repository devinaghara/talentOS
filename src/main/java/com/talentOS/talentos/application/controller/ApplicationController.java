package com.talentOS.talentos.application.controller;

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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.talentOS.talentos.application.dto.AdvanceApplicationRequest;
import com.talentOS.talentos.application.dto.ApplicationDetailResponse;
import com.talentOS.talentos.application.dto.ApplicationResponse;
import com.talentOS.talentos.application.dto.ApplicationSearchCriteria;
import com.talentOS.talentos.application.dto.CreateApplicationRequest;
import com.talentOS.talentos.application.dto.StageReasonRequest;
import com.talentOS.talentos.application.service.ApplicationService;
import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.RequiresPermission;

/** Stage changes are action endpoints, never a writable "stage" field (same reasoning as job publish/close). */
@Tag(name = "Applications", description = "Candidates in a job's pipeline. Read: APPLICATION_VIEW. Write: APPLICATION_MANAGE.")
@RestController
@RequestMapping("/api/v1/applications")
public class ApplicationController {

    private final ApplicationService applicationService;

    public ApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @RequiresPermission(Permission.APPLICATION_MANAGE)
    @Operation(summary = "Add a candidate to a job's pipeline (starts in APPLIED)")
    @ApiResponse(responseCode = "201", description = "Created, with its first history entry")
    @ApiResponse(responseCode = "404", description = "Candidate or job not found in your organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Already applied, or rejected for this job before (only a WITHDRAWN application allows a new one)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "The job is not PUBLISHED",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping
    public ResponseEntity<ApplicationDetailResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody CreateApplicationRequest request) {
        ApplicationDetailResponse created = applicationService.create(currentUser, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}")
                .buildAndExpand(created.application().id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @RequiresPermission(Permission.APPLICATION_VIEW)
    @Operation(summary = "Search applications", description = "Filters are optional and combined with AND. "
            + "Sortable by: stage, stageChangedAt, createdAt, updatedAt.")
    @ApiResponse(responseCode = "200", description = "A page of applications (without histories)")
    @GetMapping
    public PageResponse<ApplicationResponse> search(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
            @ParameterObject ApplicationSearchCriteria criteria,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return applicationService.search(currentUser, criteria, pageable);
    }

    @RequiresPermission(Permission.APPLICATION_VIEW)
    @Operation(summary = "Get an application with its full stage history")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "Not found, or belongs to another organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/{id}")
    public ApplicationDetailResponse get(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                         @PathVariable UUID id) {
        return applicationService.get(currentUser, id);
    }

    @RequiresPermission(Permission.APPLICATION_MANAGE)
    @Operation(summary = "Advance to the next stage",
            description = "Send the stage you are moving TO. It must be exactly the next one: no skipping, no going back.")
    @ApiResponse(responseCode = "200", description = "Moved; a history entry was added")
    @ApiResponse(responseCode = "409", description = "Someone else changed this application at the same moment; reload and retry",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Not the next stage, or the application is already HIRED/REJECTED/WITHDRAWN",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/advance")
    public ApplicationDetailResponse advance(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                             @PathVariable UUID id, @Valid @RequestBody AdvanceApplicationRequest request) {
        return applicationService.advance(currentUser, id, request);
    }

    @RequiresPermission(Permission.APPLICATION_MANAGE)
    @Operation(summary = "Reject (final for this job)", description = "From any active stage. The candidate can never apply to this job again.")
    @ApiResponse(responseCode = "200", description = "Rejected")
    @ApiResponse(responseCode = "422", description = "Already HIRED, REJECTED or WITHDRAWN",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/reject")
    public ApplicationDetailResponse reject(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                            @PathVariable UUID id,
                                            @Valid @RequestBody(required = false) StageReasonRequest request) {
        return applicationService.reject(currentUser, id, request == null ? null : request.reason());
    }

    @RequiresPermission(Permission.APPLICATION_MANAGE)
    @Operation(summary = "Record that the candidate withdrew", description = "From any active stage. They may apply to this job again later.")
    @ApiResponse(responseCode = "200", description = "Withdrawn")
    @ApiResponse(responseCode = "422", description = "Already HIRED, REJECTED or WITHDRAWN",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/withdraw")
    public ApplicationDetailResponse withdraw(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                              @PathVariable UUID id,
                                              @Valid @RequestBody(required = false) StageReasonRequest request) {
        return applicationService.withdraw(currentUser, id, request == null ? null : request.reason());
    }
}
