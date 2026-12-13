package com.shuklaji.apiaura.project.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.project.service.ImportExportService;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/import-export")
@RequiredArgsConstructor
public class ImportExportController {

    private final ImportExportService importExportService;

    @PostMapping("/projects/{projectId}/import")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> importCollection(
            @PathVariable UUID projectId,
            @RequestBody ImportRequest request
    ) {
        return ApiResponse.success(
                "Collection imported",
                importExportService.importCollection(
                        projectId,
                        SecurityUtils.getCurrentUserId(),
                        request.getFormat(),
                        request.getContent()
                )
        );
    }

    @GetMapping("/projects/{projectId}/export")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Map<String, Object>> exportCollection(@PathVariable UUID projectId) {
        return ApiResponse.success(
                importExportService.exportPostmanCollection(projectId, SecurityUtils.getCurrentUserId())
        );
    }

    @Getter
    @Setter
    public static class ImportRequest {
        private String format = "POSTMAN";
        private String content;
    }
}
