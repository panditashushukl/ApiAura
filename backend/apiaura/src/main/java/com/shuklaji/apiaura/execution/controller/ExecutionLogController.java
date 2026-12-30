package com.shuklaji.apiaura.execution.controller;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import com.shuklaji.apiaura.common.query.KeysetCursorCodec;
import com.shuklaji.apiaura.common.query.SortWhitelist;
import com.shuklaji.apiaura.common.response.ApiResponse;
import com.shuklaji.apiaura.common.response.CursorPageResponse;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.execution.dto.response.ExecutionLogResponse;
import com.shuklaji.apiaura.execution.entity.ExecutionLog;
import com.shuklaji.apiaura.execution.repository.ExecutionLogRepository;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/execution-logs")
@RequiredArgsConstructor
public class ExecutionLogController {

    private static final int MAX_PAGE_SIZE = 100;
    private static final Map<String, String> SORT_WHITELIST = Map.of(
            "createdAt", "createdAt",
            "durationMs", "durationMs",
            "statusCode", "statusCode",
            "sizeBytes", "sizeBytes",
            "method", "method"
    );

    private final ExecutionLogRepository executionLogRepository;
    private final ProjectAccessHelper projectAccessHelper;

    @GetMapping
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public ApiResponse<List<ExecutionLogResponse>> getLogs(@RequestParam(required = false) UUID projectId) {
        UUID userId = SecurityUtils.getCurrentUserId();
        List<ExecutionLog> rows;
        if (projectId != null) {
            projectAccessHelper.requireMember(projectId, userId);
            rows = executionLogRepository.findTop50ByProjectIdOrderByCreatedAtDesc(projectId);
        } else {
            rows = executionLogRepository.findTop50ByUserIdOrderByCreatedAtDesc(userId);
        }
        return ApiResponse.success(rows.stream().map(ExecutionLogResponse::fromEntity).toList());
    }

    @GetMapping("/paged")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public ApiResponse<PageResponse<ExecutionLogResponse>> getLogsPaged(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) HttpMethod method,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String search,
            @RequestParam(defaultValue = "createdAt") String sortBy,
            @RequestParam(defaultValue = "desc") String sortDir,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        if (projectId != null) {
            projectAccessHelper.requireMember(projectId, userId);
        }
        Sort sort = SortWhitelist.resolve(sortBy, sortDir, SORT_WHITELIST, "createdAt", Sort.Direction.DESC);
        int clampedSize = SortWhitelist.clampPageSize(size, 25, MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(Math.max(page, 0), clampedSize, sort);

        Specification<ExecutionLog> spec = buildSpec(projectId, userId, method, success, from, to, search, null);
        Page<ExecutionLog> result = executionLogRepository.findAll(spec, pageable);

        return ApiResponse.success(PageResponse.<ExecutionLogResponse>builder()
                .content(result.getContent().stream().map(ExecutionLogResponse::fromEntity).toList())
                .page(result.getNumber())
                .size(result.getSize())
                .totalElements(result.getTotalElements())
                .totalPages(result.getTotalPages())
                .first(result.isFirst())
                .last(result.isLast())
                .build());
    }

    @GetMapping("/cursor")
    @PreAuthorize("isAuthenticated()")
    @Transactional(readOnly = true)
    public ApiResponse<CursorPageResponse<ExecutionLogResponse>> getLogsCursor(
            @RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) HttpMethod method,
            @RequestParam(required = false) Boolean success,
            @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String cursor,
            @RequestParam(defaultValue = "25") int size
    ) {
        UUID userId = SecurityUtils.getCurrentUserId();
        if (projectId != null) {
            projectAccessHelper.requireMember(projectId, userId);
        }
        int clampedSize = SortWhitelist.clampPageSize(size, 25, MAX_PAGE_SIZE);
        KeysetCursorCodec.CursorToken token = KeysetCursorCodec.decode(cursor);

        Sort sort = Sort.by(new Sort.Order(Sort.Direction.DESC, "createdAt"), new Sort.Order(Sort.Direction.DESC, "id"));
        Specification<ExecutionLog> spec = buildSpec(projectId, userId, method, success, from, to, search, token);
        List<ExecutionLog> rows = executionLogRepository.findAll(spec, PageRequest.of(0, clampedSize + 1, sort)).getContent();

        boolean hasNext = rows.size() > clampedSize;
        List<ExecutionLog> pageRows = hasNext ? rows.subList(0, clampedSize) : rows;
        String nextCursor = hasNext && !pageRows.isEmpty()
                ? KeysetCursorCodec.encode(
                        pageRows.get(pageRows.size() - 1).getCreatedAt(),
                        pageRows.get(pageRows.size() - 1).getId()
                )
                : null;

        return ApiResponse.success(CursorPageResponse.<ExecutionLogResponse>builder()
                .content(pageRows.stream().map(ExecutionLogResponse::fromEntity).toList())
                .nextCursor(nextCursor)
                .hasNext(hasNext)
                .size(clampedSize)
                .sortField("createdAt")
                .sortDirection("desc")
                .build());
    }

    @DeleteMapping("/project/{projectId}")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    public ApiResponse<Void> clearProjectLogs(@PathVariable UUID projectId) {
        projectAccessHelper.requireEditor(projectId, SecurityUtils.getCurrentUserId());
        executionLogRepository.deleteAllByProjectId(projectId);
        return ApiResponse.success("Execution history cleared");
    }

    private Specification<ExecutionLog> buildSpec(
            UUID projectId,
            UUID userId,
            HttpMethod method,
            Boolean success,
            Instant from,
            Instant to,
            String search,
            KeysetCursorCodec.CursorToken cursor
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            if (projectId != null) {
                predicates.add(cb.equal(root.get("projectId"), projectId));
            } else {
                predicates.add(cb.equal(root.get("userId"), userId));
            }
            if (method != null) {
                predicates.add(cb.equal(root.get("method"), method));
            }
            if (success != null) {
                predicates.add(cb.equal(root.get("success"), success));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.like(cb.lower(root.get("resolvedUrl")), pattern));
            }
            if (cursor != null) {
                Predicate olderTs = cb.lessThan(root.get("createdAt"), cursor.timestamp());
                Predicate tieBreak = cb.and(
                        cb.equal(root.get("createdAt"), cursor.timestamp()),
                        cb.lessThan(root.get("id"), cursor.id())
                );
                predicates.add(cb.or(olderTs, tieBreak));
            }
            return cb.and(predicates.toArray(Predicate[]::new));
        };
    }
}
