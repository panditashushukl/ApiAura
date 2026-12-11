package com.shuklaji.apiaura.organization.controller;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.organization.dto.request.AddOrganizationMemberRequest;
import com.shuklaji.apiaura.organization.dto.request.UpdateOrganizationMemberRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationMemberResponse;
import com.shuklaji.apiaura.organization.service.OrganizationMemberService;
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
 * REST controller for managing {@code OrganizationMember} lifecycle within a tenant organization.
 */
@RestController
@RequestMapping("/organizations/{organizationId}/members")
@RequiredArgsConstructor
public class OrganizationMemberController {

    private static final String READ_MEMBERS_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('organization:read') or hasAuthority('user:read')";
    private static final String MANAGE_MEMBERS_GUARD =
            "hasAnyRole('SUPER_ADMIN', 'ADMIN') or hasAuthority('organization:update') or hasAuthority('user:update')";

    private final OrganizationMemberService organizationMemberService;

    @GetMapping
    @PreAuthorize(READ_MEMBERS_GUARD)
    public ApiResponse<List<OrganizationMemberResponse>> getMembers(
            @PathVariable UUID organizationId,
            @RequestParam(required = false) OrganizationMemberStatus status,
            @RequestParam(required = false) String search
    ) {
        return ApiResponse.success(organizationMemberService.getMembers(organizationId, status, search));
    }

    @GetMapping("/{userId}")
    @PreAuthorize(READ_MEMBERS_GUARD)
    public ApiResponse<OrganizationMemberResponse> getMember(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId
    ) {
        return ApiResponse.success(organizationMemberService.getMember(organizationId, userId));
    }

    @PostMapping
    @PreAuthorize(MANAGE_MEMBERS_GUARD)
    public ResponseEntity<ApiResponse<OrganizationMemberResponse>> addMember(
            @PathVariable UUID organizationId,
            @Valid @RequestBody AddOrganizationMemberRequest request
    ) {
        OrganizationMemberResponse added = organizationMemberService.addMember(organizationId, request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Member added to organization", added));
    }

    @PatchMapping("/{userId}")
    @PreAuthorize(MANAGE_MEMBERS_GUARD)
    public ApiResponse<OrganizationMemberResponse> updateMember(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId,
            @Valid @RequestBody UpdateOrganizationMemberRequest request
    ) {
        return ApiResponse.success(
                "Organization member updated",
                organizationMemberService.updateMember(organizationId, userId, request)
        );
    }

    @DeleteMapping("/{userId}")
    @PreAuthorize(MANAGE_MEMBERS_GUARD)
    public ApiResponse<Void> removeMember(
            @PathVariable UUID organizationId,
            @PathVariable UUID userId
    ) {
        organizationMemberService.removeMember(organizationId, userId);
        return ApiResponse.success("Member removed from organization");
    }
}
