package com.shuklaji.apiaura.audit.service;

import com.shuklaji.apiaura.audit.dto.response.AuditLogResponse;
import com.shuklaji.apiaura.audit.entity.ActivityAuditLog;
import com.shuklaji.apiaura.audit.repository.ActivityAuditLogRepository;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.exception.ForbiddenException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.common.query.KeysetCursorCodec;
import com.shuklaji.apiaura.common.query.SortWhitelist;
import com.shuklaji.apiaura.common.response.CursorPageResponse;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.project.dto.response.ProjectResponse;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.repository.ProjectMemberRepository;
import com.shuklaji.apiaura.project.repository.ProjectRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ActivityAuditLogServiceImpl implements ActivityAuditLogService {

    private static final int MAX_PAGE_SIZE = 100;

    private final ActivityAuditLogRepository auditLogRepository;
    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;

    @Override
    @Transactional(readOnly = true)
    public List<ProjectResponse> getAuditableProjects(UUID userId) {
        assertAdminOrSuperAdmin();
        List<Project> projects;
        if (SecurityUtils.isSuperAdmin()) {
            projects = projectRepository.findAll();
        } else {
            Map<UUID, Project> deduped = new LinkedHashMap<>();
            SecurityUtils.getCurrentOrganizationId().ifPresent(orgId ->
                    projectRepository.findAllByOrganizationId(orgId).forEach(p -> deduped.put(p.getId(), p))
            );
            projectRepository.findAllByMembersUserId(userId).forEach(p -> deduped.put(p.getId(), p));
            projects = new ArrayList<>(deduped.values());
        }
        return projects.stream().map(this::toProjectResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> getByProject(
            UUID projectId,
            UUID userId,
            AuditEntityType entityType,
            UUID entityId,
            UUID actorId,
            String actorRole,
            AuditAction action,
            Instant from,
            Instant to,
            String search,
            int page,
            int size
    ) {
        assertCanAuditProject(projectId, userId);

        PageRequest pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Specification<ActivityAuditLog> spec = buildSpec(
                projectId, entityType, entityId, actorId, actorRole, action, from, to, search, null
        );
        Page<ActivityAuditLog> result = auditLogRepository.findAll(spec, pageable);
        return toPageResponse(result);
    }

    @Override
    @Transactional(readOnly = true)
    public CursorPageResponse<AuditLogResponse> getByProjectCursor(
            UUID projectId,
            UUID userId,
            AuditEntityType entityType,
            UUID entityId,
            UUID actorId,
            String actorRole,
            AuditAction action,
            Instant from,
            Instant to,
            String search,
            String cursor,
            int size
    ) {
        assertCanAuditProject(projectId, userId);

        int clampedSize = SortWhitelist.clampPageSize(size, 25, MAX_PAGE_SIZE);
        KeysetCursorCodec.CursorToken token = KeysetCursorCodec.decode(cursor);
        Sort sort = Sort.by(
                new Sort.Order(Sort.Direction.DESC, "createdAt"),
                new Sort.Order(Sort.Direction.DESC, "id")
        );

        Specification<ActivityAuditLog> spec = buildSpec(
                projectId, entityType, entityId, actorId, actorRole, action, from, to, search, token
        );
        List<ActivityAuditLog> rows = auditLogRepository
                .findAll(spec, PageRequest.of(0, clampedSize + 1, sort))
                .getContent();

        boolean hasNext = rows.size() > clampedSize;
        List<ActivityAuditLog> pageRows = hasNext ? rows.subList(0, clampedSize) : rows;
        String nextCursor = hasNext && !pageRows.isEmpty()
                ? KeysetCursorCodec.encode(
                        pageRows.get(pageRows.size() - 1).getCreatedAt(),
                        pageRows.get(pageRows.size() - 1).getId()
                )
                : null;

        return CursorPageResponse.<AuditLogResponse>builder()
                .content(pageRows.stream().map(this::toResponse).toList())
                .nextCursor(nextCursor)
                .hasNext(hasNext)
                .size(clampedSize)
                .sortField("createdAt")
                .sortDirection("desc")
                .build();
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<AuditLogResponse> getByEntity(
            AuditEntityType entityType,
            UUID entityId,
            UUID userId,
            int page,
            int size
    ) {
        assertAdminOrSuperAdmin();

        PageRequest pageable = PageRequest.of(
                Math.max(page, 0),
                Math.min(Math.max(size, 1), MAX_PAGE_SIZE),
                Sort.by(Sort.Direction.DESC, "createdAt")
        );

        Page<ActivityAuditLog> result = auditLogRepository.findAllByEntityTypeAndEntityIdOrderByCreatedAtDesc(
                entityType, entityId, pageable
        );

        if (!result.isEmpty()) {
            assertCanAuditProject(result.getContent().get(0).getProjectId(), userId);
        } else if (entityType == AuditEntityType.PROJECT) {
            assertCanAuditProject(entityId, userId);
        }
        return toPageResponse(result);
    }

    @Override
    @Transactional(readOnly = true)
    public String exportProjectCsv(UUID projectId, UUID userId) {
        assertCanAuditProject(projectId, userId);

        Page<ActivityAuditLog> logs = auditLogRepository.findAll(
                buildSpec(projectId, null, null, null, null, null, null, null, null, null),
                PageRequest.of(0, 1000, Sort.by(Sort.Direction.DESC, "createdAt"))
        );

        StringBuilder sb = new StringBuilder("timestamp,entityType,entityName,action,actorName,actorEmail,actorRole,changedFields,traceId,ipAddress\n");
        for (ActivityAuditLog log : logs.getContent()) {
            String fields = log.getDiff() == null ? "" : log.getDiff().stream()
                    .map(d -> String.valueOf(d.get("field")))
                    .reduce((a, b) -> a + ";" + b)
                    .orElse("");
            sb.append(csvCell(log.getCreatedAt() != null ? log.getCreatedAt().toString() : "")).append(',')
                    .append(csvCell(log.getEntityType().name())).append(',')
                    .append(csvCell(log.getEntityName())).append(',')
                    .append(csvCell(log.getAction().name())).append(',')
                    .append(csvCell(log.getActorName())).append(',')
                    .append(csvCell(log.getActorEmail())).append(',')
                    .append(csvCell(log.getActorRole())).append(',')
                    .append(csvCell(fields)).append(',')
                    .append(csvCell(log.getTraceId())).append(',')
                    .append(csvCell(log.getIpAddress())).append('\n');
        }
        return sb.toString();
    }

    private void assertAdminOrSuperAdmin() {
        if (!SecurityUtils.isAdmin()) {
            throw new ForbiddenException("Change logs are restricted to Admin and Super Admin");
        }
    }

    private void assertCanAuditProject(UUID projectId, UUID userId) {
        assertAdminOrSuperAdmin();
        if (SecurityUtils.isSuperAdmin()) {
            return;
        }
        Project project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        UUID activeOrgId = SecurityUtils.getCurrentOrganizationId().orElse(null);
        boolean sameOrg = activeOrgId != null
                && project.getOrganization() != null
                && activeOrgId.equals(project.getOrganization().getId());
        boolean isMember = projectMemberRepository.existsByProjectIdAndUserId(projectId, userId);
        if (!sameOrg && !isMember) {
            throw new ForbiddenException("Admin can only access change logs for projects within their organization");
        }
    }

    private Specification<ActivityAuditLog> buildSpec(
            UUID projectId,
            AuditEntityType entityType,
            UUID entityId,
            UUID actorId,
            String actorRole,
            AuditAction action,
            Instant from,
            Instant to,
            String search,
            KeysetCursorCodec.CursorToken cursor
    ) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();
            predicates.add(cb.equal(root.get("projectId"), projectId));

            if (entityType != null) {
                predicates.add(cb.equal(root.get("entityType"), entityType));
            }
            if (entityId != null) {
                predicates.add(cb.equal(root.get("entityId"), entityId));
            }
            if (actorId != null) {
                predicates.add(cb.equal(root.get("actorId"), actorId));
            }
            if (actorRole != null && !actorRole.isBlank()) {
                predicates.add(cb.equal(cb.upper(root.get("actorRole")), actorRole.trim().toUpperCase(Locale.ROOT)));
            }
            if (action != null) {
                predicates.add(cb.equal(root.get("action"), action));
            }
            if (from != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), from));
            }
            if (to != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), to));
            }
            if (search != null && !search.isBlank()) {
                String pattern = "%" + search.trim().toLowerCase(Locale.ROOT) + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("entityName")), pattern),
                        cb.like(cb.lower(root.get("actorEmail")), pattern),
                        cb.like(cb.lower(root.get("actorName")), pattern)
                ));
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

    private PageResponse<AuditLogResponse> toPageResponse(Page<ActivityAuditLog> page) {
        List<AuditLogResponse> content = page.getContent().stream()
                .map(this::toResponse)
                .toList();
        return PageResponse.<AuditLogResponse>builder()
                .content(content)
                .page(page.getNumber())
                .size(page.getSize())
                .totalElements(page.getTotalElements())
                .totalPages(page.getTotalPages())
                .first(page.isFirst())
                .last(page.isLast())
                .build();
    }

    private AuditLogResponse toResponse(ActivityAuditLog log) {
        return AuditLogResponse.builder()
                .id(log.getId())
                .organizationId(log.getOrganizationId())
                .projectId(log.getProjectId())
                .entityType(log.getEntityType())
                .entityId(log.getEntityId())
                .entityName(log.getEntityName())
                .action(log.getAction())
                .actorId(log.getActorId())
                .actorName(log.getActorName())
                .actorEmail(log.getActorEmail())
                .actorRole(log.getActorRole())
                .beforeState(log.getBeforeState())
                .afterState(log.getAfterState())
                .diff(log.getDiff())
                .traceId(log.getTraceId())
                .ipAddress(log.getIpAddress())
                .userAgent(log.getUserAgent())
                .createdAt(log.getCreatedAt())
                .build();
    }

    private ProjectResponse toProjectResponse(Project p) {
        return ProjectResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .description(p.getDescription())
                .baseUrl(p.getBaseUrl())
                .organizationId(p.getOrganization() != null ? p.getOrganization().getId() : null)
                .createdBy(p.getCreatedBy() != null ? p.getCreatedBy().getId() : null)
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .build();
    }

    private String csvCell(String val) {
        if (val == null) return "\"\"";
        return "\"" + val.replace("\"", "\"\"") + "\"";
    }
}
