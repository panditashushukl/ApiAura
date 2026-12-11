package com.shuklaji.apiaura.organization.service;

import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.organization.dto.request.CreateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.request.UpdateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationResponse;

import java.util.List;
import java.util.UUID;

/**
 * Modular service contract for multi-tenant organization CRUD and ownership management.
 */
public interface OrganizationService {

    OrganizationResponse create(UUID ownerId, CreateOrganizationRequest request);

    OrganizationResponse getById(UUID organizationId);

    OrganizationResponse getBySlug(String slug);

    List<OrganizationResponse> getAccessible(boolean all, OrganizationStatus status, String search);

    PageResponse<OrganizationResponse> searchPaged(
            boolean all,
            OrganizationStatus status,
            String search,
            int page,
            int size
    );

    List<OrganizationResponse> getAll();

    List<OrganizationResponse> getByOwner(UUID ownerId);

    OrganizationResponse update(UUID organizationId, UpdateOrganizationRequest request);

    OrganizationResponse updateStatus(UUID organizationId, OrganizationStatus status);

    void delete(UUID organizationId);
}
