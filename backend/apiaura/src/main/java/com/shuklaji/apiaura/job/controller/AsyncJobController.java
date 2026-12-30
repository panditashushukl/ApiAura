package com.shuklaji.apiaura.job.controller;

import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.job.dto.response.AsyncJobResponse;
import com.shuklaji.apiaura.job.entity.AsyncJob;
import com.shuklaji.apiaura.job.service.AsyncJobService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/jobs")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class AsyncJobController {

    private final AsyncJobService asyncJobService;

    @GetMapping
    public ApiResponse<PageResponse<AsyncJobResponse>> listJobs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.success(asyncJobService.listUserJobs(SecurityUtils.getCurrentUserId(), page, size));
    }

    @GetMapping("/{jobId}")
    public ApiResponse<AsyncJobResponse> getJob(@PathVariable UUID jobId) {
        return ApiResponse.success(asyncJobService.getJob(jobId, SecurityUtils.getCurrentUserId()));
    }

    @GetMapping("/{jobId}/download")
    public ResponseEntity<String> downloadResult(@PathVariable UUID jobId) {
        AsyncJob job = asyncJobService.getCompletedJobForDownload(jobId, SecurityUtils.getCurrentUserId());
        String contentType = job.getContentType() != null ? job.getContentType() : MediaType.TEXT_PLAIN_VALUE;
        String fileName = job.getFileName() != null ? job.getFileName() : "job-result.txt";
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + fileName + "\"")
                .contentType(MediaType.parseMediaType(contentType))
                .body(job.getResultContent());
    }
}
