package com.talentOS.talentos.job.controller;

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
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.RequiresPermission;
import com.talentOS.talentos.job.dto.JobRequest;
import com.talentOS.talentos.job.dto.JobResponse;
import com.talentOS.talentos.job.dto.JobSearchCriteria;
import com.talentOS.talentos.job.service.JobService;

/**
 * Lifecycle changes are separate POST "action" endpoints (/publish, /close) rather than PUT {"status": ...}:
 * each is one business operation with its own rules, permission and audit trail, and a client cannot
 * smuggle a status change inside an ordinary edit.
 */
@Tag(name = "Jobs", description = "Open positions of your organization. Read: JOB_VIEW. Write: JOB_MANAGE.")
@RestController
@RequestMapping("/api/v1/jobs")
public class JobController {

    private final JobService jobService;

    public JobController(JobService jobService) {
        this.jobService = jobService;
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Create a job (starts as DRAFT)")
    @ApiResponse(responseCode = "201", description = "Created as DRAFT")
    @ApiResponse(responseCode = "422", description = "Min experience above max, or a skill both required and preferred",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping
    public ResponseEntity<JobResponse> create(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                              @Valid @RequestBody JobRequest request) {
        JobResponse created = jobService.create(currentUser, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @RequiresPermission(Permission.JOB_VIEW)
    @Operation(summary = "Search jobs", description = "All filters are optional and combined with AND. "
            + "Sortable by: title, status, employmentType, workplaceType, createdAt, updatedAt, publishedAt.")
    @ApiResponse(responseCode = "200", description = "A page of jobs")
    @ApiResponse(responseCode = "400", description = "Unknown filter value or sort field",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping
    public PageResponse<JobResponse> search(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
            @ParameterObject @Valid JobSearchCriteria criteria,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return jobService.search(currentUser, criteria, pageable);
    }

    @RequiresPermission(Permission.JOB_VIEW)
    @Operation(summary = "Get a job")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "Not found, or belongs to another organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/{id}")
    public JobResponse get(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                           @PathVariable UUID id) {
        return jobService.get(currentUser, id);
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Replace a job's content", description = "Allowed while DRAFT or PUBLISHED. Does not change the status.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "422", description = "The job is CLOSED, or the content breaks a rule",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PutMapping("/{id}")
    public JobResponse update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                              @PathVariable UUID id, @Valid @RequestBody JobRequest request) {
        return jobService.update(currentUser, id, request);
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Delete a draft job", description = "Only DRAFT jobs can be deleted; close a published job instead.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @ApiResponse(responseCode = "422", description = "The job is not a DRAFT",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                       @PathVariable UUID id) {
        jobService.delete(currentUser, id);
        return ResponseEntity.noContent().build();
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Publish a job (DRAFT → PUBLISHED)", description = "Needs a description and at least one required skill.")
    @ApiResponse(responseCode = "200", description = "Published")
    @ApiResponse(responseCode = "422", description = "Not a DRAFT, or incomplete",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/publish")
    public JobResponse publish(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                               @PathVariable UUID id) {
        return jobService.publish(currentUser, id);
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Unpublish a job (PUBLISHED → DRAFT)")
    @ApiResponse(responseCode = "200", description = "Back to DRAFT")
    @ApiResponse(responseCode = "422", description = "The job is not PUBLISHED",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/unpublish")
    public JobResponse unpublish(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                 @PathVariable UUID id) {
        return jobService.unpublish(currentUser, id);
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Close a job (DRAFT or PUBLISHED → CLOSED)", description = "Final: a closed job is read-only.")
    @ApiResponse(responseCode = "200", description = "Closed")
    @ApiResponse(responseCode = "422", description = "Already CLOSED",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/close")
    public JobResponse close(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                             @PathVariable UUID id) {
        return jobService.close(currentUser, id);
    }
}
