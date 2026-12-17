package com.talentOS.talentos.application.controller;

import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.talentOS.talentos.application.dto.PipelineResponse;
import com.talentOS.talentos.application.service.ApplicationService;
import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.RequiresPermission;

/** Lives under /jobs (it describes a job) but in the application module (it counts applications). */
@Tag(name = "Applications")
@RestController
public class JobPipelineController {

    private final ApplicationService applicationService;

    public JobPipelineController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @RequiresPermission(Permission.APPLICATION_VIEW)
    @Operation(summary = "Pipeline counts for a job", description = "Number of applications per stage, every stage included.")
    @ApiResponse(responseCode = "200", description = "Counts")
    @ApiResponse(responseCode = "404", description = "Job not found, or belongs to another organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/api/v1/jobs/{jobId}/pipeline")
    public PipelineResponse pipeline(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                     @PathVariable UUID jobId) {
        return applicationService.pipeline(currentUser, jobId);
    }
}
