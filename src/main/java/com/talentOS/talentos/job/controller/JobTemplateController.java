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
import com.talentOS.talentos.job.dto.JobResponse;
import com.talentOS.talentos.job.dto.JobTemplateRequest;
import com.talentOS.talentos.job.dto.JobTemplateResponse;
import com.talentOS.talentos.job.service.JobTemplateService;

@Tag(name = "Job templates", description = "Reusable starting points for jobs. Read: JOB_VIEW. Write: JOB_MANAGE.")
@RestController
@RequestMapping("/api/v1/job-templates")
public class JobTemplateController {

    private final JobTemplateService templateService;

    public JobTemplateController(JobTemplateService templateService) {
        this.templateService = templateService;
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Create a job template")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "409", description = "A template with this name already exists (names ignore case)",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping
    public ResponseEntity<JobTemplateResponse> create(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Valid @RequestBody JobTemplateRequest request) {
        JobTemplateResponse created = templateService.create(currentUser, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @RequiresPermission(Permission.JOB_VIEW)
    @Operation(summary = "List job templates", description = "Sortable by: name, createdAt, updatedAt.")
    @GetMapping
    public PageResponse<JobTemplateResponse> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
            @ParameterObject @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        return templateService.list(currentUser, pageable);
    }

    @RequiresPermission(Permission.JOB_VIEW)
    @Operation(summary = "Get a job template")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "Not found, or belongs to another organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/{id}")
    public JobTemplateResponse get(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                   @PathVariable UUID id) {
        return templateService.get(currentUser, id);
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Replace a job template", description = "Jobs already created from it are not changed.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "409", description = "Another template already has this name",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PutMapping("/{id}")
    public JobTemplateResponse update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                      @PathVariable UUID id, @Valid @RequestBody JobTemplateRequest request) {
        return templateService.update(currentUser, id, request);
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Delete a job template", description = "Jobs already created from it are not affected.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                       @PathVariable UUID id) {
        templateService.delete(currentUser, id);
        return ResponseEntity.noContent().build();
    }

    @RequiresPermission(Permission.JOB_MANAGE)
    @Operation(summary = "Create a DRAFT job from a template", description = "Copies the template's content into a new job.")
    @ApiResponse(responseCode = "201", description = "Job created as DRAFT; Location points at /api/v1/jobs/{jobId}")
    @ApiResponse(responseCode = "404", description = "Template not found, or belongs to another organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/jobs")
    public ResponseEntity<JobResponse> createJob(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                                 @PathVariable UUID id) {
        JobResponse created = templateService.createJob(currentUser, id);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath().path("/api/v1/jobs/{id}")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }
}
