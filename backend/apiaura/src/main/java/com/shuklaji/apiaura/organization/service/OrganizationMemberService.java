package com.shuklaji.apiaura.organization.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.organization.dto.request.AddOrganizationMemberRequest;
import com.shuklaji.apiaura.organization.dto.request.UpdateOrganizationMemberRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationMemberResponse;

import java.util.List;
import java.util.UUID;

/**
 * Modular service contract for managing {@code OrganizationMember} lifecycle inside a tenant organization.
 */
public interface OrganizationMemberService {

    List<OrganizationMemberResponse> getMembers(
            UUID organizationId,
            OrganizationMemberStatus status,
            String search
    );

    OrganizationMemberResponse getMember(UUID organizationId, UUID userId);

    OrganizationMemberResponse addMember(UUID organizationId, AddOrganizationMemberRequest request);

    OrganizationMemberResponse updateMember(
            UUID organizationId,
            UUID userId,
            UpdateOrganizationMemberRequest request
    );

    void removeMember(UUID organizationId, UUID userId);
}
