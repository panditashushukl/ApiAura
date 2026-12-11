package com.shuklaji.apiaura.organization.controller;

import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.organization.dto.request.CreateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.request.UpdateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationResponse;
import com.shuklaji.apiaura.organization.service.OrganizationService;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * REST controller for multi-tenant organization CRUD, search/pagination, and status operations.
 */
@RestController
@RequestMapping("/organizations")
@RequiredArgsConstructor
public class OrganizationController {

    private final OrganizationService organizationService;
    private final UserService userService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<OrganizationResponse>> getAccessible(
            @RequestParam(required = false, defaultValue = "false") boolean all,
            @RequestParam(required = false) OrganizationStatus status,
            @RequestParam(required = false) String search
    ) {
        return ApiResponse.success(organizationService.getAccessible(all, status, search));
    }

    @GetMapping("/all")
    @PreAuthorize("hasRole('SUPER_ADMIN')")
    public ApiResponse<List<OrganizationResponse>> getAll() {
        return ApiResponse.success(organizationService.getAll());
    }

    @GetMapping("/paged")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<PageResponse<OrganizationResponse>> searchPaged(
            @RequestParam(required = false, defaultValue = "false") boolean all,
            @RequestParam(required = false) OrganizationStatus status,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.success(organizationService.searchPaged(all, status, search, page, size));
    }

    @GetMapping("/{organizationId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<OrganizationResponse> getById(@PathVariable UUID organizationId) {
        return ApiResponse.success(organizationService.getById(organizationId));
    }

    @GetMapping("/slug/{slug}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<OrganizationResponse> getBySlug(@PathVariable String slug) {
        return ApiResponse.success(organizationService.getBySlug(slug));
    }

    @GetMapping("/{organizationId}/users")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('user:read')")
    public ApiResponse<List<UserResponse>> getUsersByOrganization(@PathVariable UUID organizationId) {
        return ApiResponse.success(userService.getByOrganizationId(organizationId));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<OrganizationResponse>> create(
            @Valid @RequestBody CreateOrganizationRequest request
    ) {
        OrganizationResponse created = organizationService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Organization created", created));
    }

    @PatchMapping("/{organizationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('organization:update')")
    public ApiResponse<OrganizationResponse> update(
            @PathVariable UUID organizationId,
            @Valid @RequestBody UpdateOrganizationRequest request
    ) {
        return ApiResponse.success("Organization updated", organizationService.update(organizationId, request));
    }

    @PatchMapping("/{organizationId}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('organization:update')")
    public ApiResponse<OrganizationResponse> updateStatus(
            @PathVariable UUID organizationId,
            @RequestParam OrganizationStatus status
    ) {
        return ApiResponse.success(
                "Organization status updated",
                organizationService.updateStatus(organizationId, status)
        );
    }

    @DeleteMapping("/{organizationId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('organization:delete')")
    public ApiResponse<Void> delete(@PathVariable UUID organizationId) {
        organizationService.delete(organizationId);
        return ApiResponse.success("Organization deleted");
    }
}
