package com.talentOS.talentos.candidate.controller;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.talentOS.talentos.candidate.dto.ResumeResponse;
import com.talentOS.talentos.candidate.service.ResumeDownload;
import com.talentOS.talentos.candidate.service.ResumeService;
import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.RequiresPermission;

@Tag(name = "Resumes", description = "A candidate's resume files. Read/download: CANDIDATE_VIEW. Upload/delete: CANDIDATE_MANAGE.")
@RestController
@RequestMapping("/api/v1/candidates/{candidateId}/resumes")
public class ResumeController {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    private final ResumeService resumeService;

    public ResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @RequiresPermission(Permission.CANDIDATE_MANAGE)
    @Operation(summary = "Upload a resume (PDF or DOCX, max 5 MB)",
            description = "multipart/form-data with one part named 'file'. The type is detected from the file's content.")
    @ApiResponse(responseCode = "201", description = "Stored; becomes the candidate's current resume")
    @ApiResponse(responseCode = "413", description = "Larger than 5 MB",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "415", description = "Not a PDF or DOCX (whatever its name says), or a macro-enabled document",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ResumeResponse> upload(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                                 @PathVariable UUID candidateId,
                                                 @RequestPart("file") MultipartFile file) {
        ResumeResponse created = resumeService.upload(currentUser, candidateId, file);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}/content")
                .buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @RequiresPermission(Permission.CANDIDATE_VIEW)
    @Operation(summary = "List a candidate's resumes, newest first")
    @ApiResponse(responseCode = "200", description = "Metadata only")
    @ApiResponse(responseCode = "404", description = "Candidate not found, or belongs to another organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping
    public List<ResumeResponse> list(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                     @PathVariable UUID candidateId) {
        return resumeService.list(currentUser, candidateId);
    }

    /**
     * Always served as an ATTACHMENT with the content type we detected, never inline with what the uploader claimed:
     * the browser downloads the file instead of rendering it inside our origin. Spring Security already adds
     * X-Content-Type-Options: nosniff and Cache-Control: no-store to every response.
     */
    @RequiresPermission(Permission.CANDIDATE_VIEW)
    @Operation(summary = "Download a resume", description = "Every download is recorded in the audit log.")
    @ApiResponse(responseCode = "200", description = "The file", content = {
            @Content(mediaType = MediaType.APPLICATION_PDF_VALUE, schema = @Schema(type = "string", format = "binary")),
            @Content(mediaType = DOCX, schema = @Schema(type = "string", format = "binary"))})
    @ApiResponse(responseCode = "404", description = "Not found, or belongs to another candidate/organization",
            content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE, schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/{resumeId}/content")
    public ResponseEntity<Resource> download(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                             @PathVariable UUID candidateId, @PathVariable UUID resumeId) {
        ResumeDownload download = resumeService.download(currentUser, candidateId, resumeId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(download.format().contentType()))
                .contentLength(download.sizeBytes())
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                        .filename(download.fileName(), StandardCharsets.UTF_8) // RFC 5987: non-ASCII names survive
                        .build().toString())
                .body(download.content());
    }

    @RequiresPermission(Permission.CANDIDATE_MANAGE)
    @Operation(summary = "Delete a resume")
    @ApiResponse(responseCode = "204", description = "Deleted; the file is removed after the commit")
    @DeleteMapping("/{resumeId}")
    public ResponseEntity<Void> delete(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                       @PathVariable UUID candidateId, @PathVariable UUID resumeId) {
        resumeService.delete(currentUser, candidateId, resumeId);
        return ResponseEntity.noContent().build();
    }
}
