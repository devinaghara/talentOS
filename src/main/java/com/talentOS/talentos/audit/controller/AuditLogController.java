package com.talentOS.talentos.audit.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.talentOS.talentos.audit.dto.AuditLogResponse;
import com.talentOS.talentos.audit.entity.AuditAction;
import com.talentOS.talentos.audit.service.AuditService;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.common.security.Permission;
import com.talentOS.talentos.common.security.RequiresPermission;

@Tag(name = "Audit log", description = "Security-relevant events in your organization (AUDIT_LOG_VIEW)")
@RestController
@RequestMapping("/api/v1/audit-logs")
public class AuditLogController {

    private final AuditService auditService;

    public AuditLogController(AuditService auditService) {
        this.auditService = auditService;
    }

    @RequiresPermission(Permission.AUDIT_LOG_VIEW)
    @Operation(summary = "List my organization's audit log", description = "Newest first. Read-only: entries can never be changed or deleted.")
    @ApiResponse(responseCode = "200", description = "A page of audit entries")
    @GetMapping
    public PageResponse<AuditLogResponse> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
            @Parameter(description = "Only entries of this action") @RequestParam(required = false) AuditAction action,
            @ParameterObject @PageableDefault(size = 50, sort = "occurredAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return auditService.list(currentUser, action, pageable);
    }
}
