package com.shuklaji.apiaura.folder.service;

import com.shuklaji.apiaura.folder.dto.request.CreateFolderRequest;
import com.shuklaji.apiaura.folder.dto.request.UpdateFolderRequest;
import com.shuklaji.apiaura.folder.dto.response.FolderResponse;

import java.util.List;
import java.util.UUID;

public interface FolderService {

    List<FolderResponse> getByProject(UUID projectId, UUID userId);

    FolderResponse getById(UUID folderId, UUID userId);

    FolderResponse create(UUID userId, CreateFolderRequest request);

    FolderResponse update(UUID folderId, UUID userId, UpdateFolderRequest request);

    void delete(UUID folderId, UUID userId);
}
