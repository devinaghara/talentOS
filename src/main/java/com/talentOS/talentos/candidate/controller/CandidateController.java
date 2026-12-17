package com.talentOS.talentos.candidate.controller;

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

import com.talentOS.talentos.candidate.dto.CandidateRequest;
import com.talentOS.talentos.candidate.dto.CandidateResponse;
import com.talentOS.talentos.candidate.dto.CandidateSearchCriteria;
import com.talentOS.talentos.candidate.service.CandidateService;
import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.RequiresPermission;

@Tag(name = "Candidates", description = "Your organization's talent pool (personal data). Read: CANDIDATE_VIEW. Write: CANDIDATE_MANAGE.")
@RestController
@RequestMapping("/api/v1/candidates")
public class CandidateController {

    private final CandidateService candidateService;

    public CandidateController(CandidateService candidateService) {
        this.candidateService = candidateService;
    }

    @RequiresPermission(Permission.CANDIDATE_MANAGE)
    @Operation(summary = "Add a candidate")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "409", description = "A candidate with this email already exists in your organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "422", description = "Dates out of order or a non-http(s) link",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping
    public ResponseEntity<CandidateResponse> create(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                                    @Valid @RequestBody CandidateRequest request) {
        CandidateResponse created = candidateService.create(currentUser, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @RequiresPermission(Permission.CANDIDATE_VIEW)
    @Operation(summary = "Search candidates", description = "All filters are optional and combined with AND. "
            + "Sortable by: firstName, lastName, email, yearsOfExperience, createdAt, updatedAt.")
    @ApiResponse(responseCode = "200", description = "A page of candidates")
    @GetMapping
    public PageResponse<CandidateResponse> search(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
            @ParameterObject @Valid CandidateSearchCriteria criteria,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return candidateService.search(currentUser, criteria, pageable);
    }

    @RequiresPermission(Permission.CANDIDATE_VIEW)
    @Operation(summary = "Get a candidate")
    @ApiResponse(responseCode = "200", description = "Found")
    @ApiResponse(responseCode = "404", description = "Not found, or belongs to another organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/{id}")
    public CandidateResponse get(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                 @PathVariable UUID id) {
        return candidateService.get(currentUser, id);
    }

    @RequiresPermission(Permission.CANDIDATE_MANAGE)
    @Operation(summary = "Replace a candidate's profile", description = "Lists (skills, experience, education, links) are replaced as a whole.")
    @ApiResponse(responseCode = "200", description = "Updated")
    @ApiResponse(responseCode = "409", description = "Another candidate already has this email",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PutMapping("/{id}")
    public CandidateResponse update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                    @PathVariable UUID id, @Valid @RequestBody CandidateRequest request) {
        return candidateService.update(currentUser, id, request);
    }

    @RequiresPermission(Permission.CANDIDATE_MANAGE)
    @Operation(summary = "Delete a candidate and all their resumes", description = "Permanent erasure of the person's data. Audited.")
    @ApiResponse(responseCode = "204", description = "Deleted")
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                       @PathVariable UUID id) {
        candidateService.delete(currentUser, id);
        return ResponseEntity.noContent().build();
    }
}
