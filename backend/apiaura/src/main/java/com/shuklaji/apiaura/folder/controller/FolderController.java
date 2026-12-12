package com.shuklaji.apiaura.folder.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.folder.dto.request.CreateFolderRequest;
import com.shuklaji.apiaura.folder.dto.request.UpdateFolderRequest;
import com.shuklaji.apiaura.folder.dto.response.FolderResponse;
import com.shuklaji.apiaura.folder.service.FolderService;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/folders")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;

    @GetMapping("/project/{projectId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<FolderResponse>> getByProject(@PathVariable UUID projectId) {
        return ApiResponse.success(folderService.getByProject(projectId, SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/{folderId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<FolderResponse> getById(@PathVariable UUID folderId) {
        return ApiResponse.success(folderService.getById(folderId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<FolderResponse>> create(
            @Valid @RequestBody CreateFolderRequest request
    ) {
        FolderResponse created = folderService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Folder created", created));
    }

    @PatchMapping("/{folderId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<FolderResponse> update(
            @PathVariable UUID folderId,
            @Valid @RequestBody UpdateFolderRequest request
    ) {
        return ApiResponse.success(
                "Folder updated",
                folderService.update(folderId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @DeleteMapping("/{folderId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> delete(@PathVariable UUID folderId) {
        folderService.delete(folderId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("Folder deleted");
    }
}
