package com.talentOS.talentos.user.controller;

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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import com.talentOS.talentos.common.exception.ApiErrorResponse;
import com.talentOS.talentos.common.response.PageResponse;
import com.talentOS.talentos.common.security.AuthenticatedUser;
import com.talentOS.talentos.user.dto.CreateUserRequest;
import com.talentOS.talentos.user.dto.UpdateUserRequest;
import com.talentOS.talentos.user.dto.UserResponse;
import com.talentOS.talentos.user.service.UserService;

/**
 * Members of the caller's own organization. There is no organizationId in any URL:
 * the tenant always comes from the access token.
 */
@Tag(name = "Users", description = "Members of your organization. Read: any member. Write: ORG_ADMIN.")
@RestController
@RequestMapping("/api/v1/users")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @Operation(summary = "List members of my organization")
    @GetMapping
    public PageResponse<UserResponse> list(
            @Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
            @ParameterObject @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.DESC) Pageable pageable) {
        return userService.list(currentUser, pageable);
    }

    @Operation(summary = "Get a member of my organization")
    @ApiResponse(responseCode = "404", description = "Not found, or belongs to another organization",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @GetMapping("/{id}")
    public UserResponse get(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                            @PathVariable UUID id) {
        return userService.get(currentUser, id);
    }

    @Operation(summary = "Add a member to my organization (ORG_ADMIN)")
    @ApiResponse(responseCode = "201", description = "Created")
    @ApiResponse(responseCode = "403", description = "Caller is not ORG_ADMIN", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @ApiResponse(responseCode = "409", description = "Email already in use", content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping
    public ResponseEntity<UserResponse> create(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                               @Valid @RequestBody CreateUserRequest request) {
        UserResponse created = userService.create(currentUser, request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest().path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Update a member's name and role (ORG_ADMIN)")
    @ApiResponse(responseCode = "422", description = "Would leave the organization without an active ORG_ADMIN",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PutMapping("/{id}")
    public UserResponse update(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                               @PathVariable UUID id, @Valid @RequestBody UpdateUserRequest request) {
        return userService.update(currentUser, id, request);
    }

    @Operation(summary = "Disable a member (ORG_ADMIN); revokes their sessions")
    @ApiResponse(responseCode = "422", description = "Self-disable, already disabled, or last active ORG_ADMIN",
            content = @Content(schema = @Schema(implementation = ApiErrorResponse.class)))
    @PostMapping("/{id}/disable")
    public UserResponse disable(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                                @PathVariable UUID id) {
        return userService.disable(currentUser, id);
    }

    @Operation(summary = "Re-enable a disabled member (ORG_ADMIN)")
    @PostMapping("/{id}/enable")
    public UserResponse enable(@Parameter(hidden = true) @AuthenticationPrincipal AuthenticatedUser currentUser,
                               @PathVariable UUID id) {
        return userService.enable(currentUser, id);
    }
}
