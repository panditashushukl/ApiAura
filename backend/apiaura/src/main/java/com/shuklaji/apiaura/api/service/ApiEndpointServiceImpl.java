package com.shuklaji.apiaura.api.service;

import com.shuklaji.apiaura.api.dto.request.CreateApiEndpointRequest;
import com.shuklaji.apiaura.api.dto.request.UpdateApiEndpointRequest;
import com.shuklaji.apiaura.api.dto.response.ApiEndpointResponse;
import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.folder.repository.FolderRepository;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ApiEndpointServiceImpl implements ApiEndpointService {

    private final ApiEndpointRepository apiEndpointRepository;
    private final FolderRepository folderRepository;
    private final ProjectAccessHelper projectAccessHelper;

    @Override
    @Transactional(readOnly = true)
    public List<ApiEndpointResponse> getByFolder(UUID folderId, UUID userId) {
        Folder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
        projectAccessHelper.requireMember(folder.getProject().getId(), userId);

        return apiEndpointRepository.findAllByFolderIdOrderBySortOrderAsc(folderId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ApiEndpointResponse getById(UUID apiId, UUID userId) {
        ApiEndpoint api = apiEndpointRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found"));
        projectAccessHelper.requireMember(api.getFolder().getProject().getId(), userId);
        return toResponse(api);
    }

    @Override
    @Transactional
    public ApiEndpointResponse create(UUID userId, CreateApiEndpointRequest request) {
        Folder folder = folderRepository.findById(request.getFolderId())
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
        projectAccessHelper.requireEditor(folder.getProject().getId(), userId);

        ApiEndpoint api = new ApiEndpoint();
        api.setFolder(folder);
        api.setName(request.getName().trim());
        api.setDescription(request.getDescription());
        api.setMethod(request.getMethod() != null ? request.getMethod() : HttpMethod.GET);
        api.setUrl(request.getUrl().trim());
        api.setHeaders(request.getHeaders());
        api.setQueryParams(request.getQueryParams());
        api.setBody(request.getBody());
        api.setAuthConfig(request.getAuthConfig());
        api.setSortOrder(request.getSortOrder() != null ? request.getSortOrder() : 0);

        return toResponse(apiEndpointRepository.save(api));
    }

    @Override
    @Transactional
    public ApiEndpointResponse update(UUID apiId, UUID userId, UpdateApiEndpointRequest request) {
        ApiEndpoint api = apiEndpointRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found"));
        UUID projectId = api.getFolder().getProject().getId();
        projectAccessHelper.requireEditor(projectId, userId);

        if (request.getFolderId() != null) {
            Folder targetFolder = folderRepository.findById(request.getFolderId())
                    .orElseThrow(() -> new ResourceNotFoundException("Target folder not found"));
            if (!targetFolder.getProject().getId().equals(projectId)) {
                throw new BadRequestException("Target folder must belong to the same project");
            }
            api.setFolder(targetFolder);
        }
        if (request.getName() != null && !request.getName().isBlank()) {
            api.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            api.setDescription(request.getDescription());
        }
        if (request.getMethod() != null) {
            api.setMethod(request.getMethod());
        }
        if (request.getUrl() != null && !request.getUrl().isBlank()) {
            api.setUrl(request.getUrl().trim());
        }
        if (request.getHeaders() != null) {
            api.setHeaders(request.getHeaders());
        }
        if (request.getQueryParams() != null) {
            api.setQueryParams(request.getQueryParams());
        }
        if (request.getBody() != null) {
            api.setBody(request.getBody());
        }
        if (request.getAuthConfig() != null) {
            api.setAuthConfig(request.getAuthConfig());
        }
        if (request.getSortOrder() != null) {
            api.setSortOrder(request.getSortOrder());
        }

        return toResponse(apiEndpointRepository.save(api));
    }

    @Override
    @Transactional
    public void delete(UUID apiId, UUID userId) {
        ApiEndpoint api = apiEndpointRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found"));
        projectAccessHelper.requireEditor(api.getFolder().getProject().getId(), userId);
        apiEndpointRepository.delete(api);
    }

    private ApiEndpointResponse toResponse(ApiEndpoint api) {
        return ApiEndpointResponse.builder()
                .id(api.getId())
                .folderId(api.getFolder().getId())
                .projectId(api.getFolder().getProject().getId())
                .name(api.getName())
                .description(api.getDescription())
                .method(api.getMethod())
                .url(api.getUrl())
                .headers(api.getHeaders())
                .queryParams(api.getQueryParams())
                .body(api.getBody())
                .authConfig(api.getAuthConfig())
                .sortOrder(api.getSortOrder())
                .createdAt(api.getCreatedAt())
                .updatedAt(api.getUpdatedAt())
                .build();
    }
}
