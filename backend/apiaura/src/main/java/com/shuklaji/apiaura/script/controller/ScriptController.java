package com.shuklaji.apiaura.script.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.script.dto.request.CreateScriptRequest;
import com.shuklaji.apiaura.script.dto.request.UpdateScriptRequest;
import com.shuklaji.apiaura.script.dto.response.ScriptResponse;
import com.shuklaji.apiaura.script.service.ScriptService;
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

@RestController
@RequestMapping("/scripts")
@RequiredArgsConstructor
public class ScriptController {

    private final ScriptService scriptService;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<List<ScriptResponse>> getScripts(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) UUID folderId,
            @RequestParam(required = false) UUID apiId
    ) {
        return ApiResponse.success(
                scriptService.getScripts(projectId, folderId, apiId, SecurityUtils.getCurrentUserId())
        );
    }

    @GetMapping("/{scriptId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ScriptResponse> getById(@PathVariable UUID scriptId) {
        return ApiResponse.success(scriptService.getById(scriptId, SecurityUtils.getCurrentUserId()));
    }

    @PostMapping
    @PreAuthorize("isAuthenticated()")
    public ResponseEntity<ApiResponse<ScriptResponse>> create(
            @Valid @RequestBody CreateScriptRequest request
    ) {
        ScriptResponse created = scriptService.create(SecurityUtils.getCurrentUserId(), request);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.success("Script created", created));
    }

    @PatchMapping("/{scriptId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<ScriptResponse> update(
            @PathVariable UUID scriptId,
            @Valid @RequestBody UpdateScriptRequest request
    ) {
        return ApiResponse.success(
                "Script updated",
                scriptService.update(scriptId, SecurityUtils.getCurrentUserId(), request)
        );
    }

    @DeleteMapping("/{scriptId}")
    @PreAuthorize("isAuthenticated()")
    public ApiResponse<Void> delete(@PathVariable UUID scriptId) {
        scriptService.delete(scriptId, SecurityUtils.getCurrentUserId());
        return ApiResponse.success("Script deleted");
    }
}
