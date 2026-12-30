package com.shuklaji.apiaura.api.repository;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ApiEndpointRepository extends JpaRepository<ApiEndpoint, UUID> {

    List<ApiEndpoint> findAllByFolderIdOrderBySortOrderAsc(UUID folderId);

    List<ApiEndpoint> findAllByFolderProjectIdOrderBySortOrderAsc(UUID projectId);
}
