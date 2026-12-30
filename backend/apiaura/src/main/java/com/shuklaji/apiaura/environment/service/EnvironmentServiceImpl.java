package com.shuklaji.apiaura.environment.service;

import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.audit.util.AuditSnapshotMapper;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.environment.dto.request.CreateEnvironmentRequest;
import com.shuklaji.apiaura.environment.dto.request.UpdateEnvironmentRequest;
import com.shuklaji.apiaura.environment.dto.response.EnvironmentResponse;
import com.shuklaji.apiaura.environment.entity.Environment;
import com.shuklaji.apiaura.environment.repository.EnvironmentRepository;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EnvironmentServiceImpl implements EnvironmentService {

    private final EnvironmentRepository environmentRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final AuditEventPublisher auditPublisher;

    @Override
    @Transactional(readOnly = true)
    public List<EnvironmentResponse> getByProject(UUID projectId, UUID userId) {
        projectAccessHelper.requireMember(projectId, userId);
        return environmentRepository.findAllByProjectId(projectId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public EnvironmentResponse getById(UUID environmentId, UUID userId) {
        Environment env = environmentRepository.findById(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
        projectAccessHelper.requireMember(env.getProject().getId(), userId);
        return toResponse(env);
    }

    @Override
    @Transactional
    public EnvironmentResponse create(UUID userId, CreateEnvironmentRequest request) {
        Project project = projectAccessHelper.requireEditor(request.getProjectId(), userId);
        String name = request.getName().trim();

        if (environmentRepository.existsByProjectIdAndName(project.getId(), name)) {
            throw new BadRequestException("Environment with this name already exists in the project");
        }

        boolean makeDefault = Boolean.TRUE.equals(request.getIsDefault());
        if (makeDefault) {
            clearExistingDefault(project.getId());
        }

        Environment env = new Environment();
        env.setProject(project);
        env.setName(name);
        env.setDescription(request.getDescription());
        Map<String, Object> vars = request.getVariables() != null ? request.getVariables() : new HashMap<>();
        env.setVariables(vars);
        env.setDisabledVariables(sanitizeDisabledVariables(request.getDisabledVariables(), vars));
        env.setDefault(makeDefault);

        Environment saved = environmentRepository.save(env);
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.ENVIRONMENT, saved.getId(), saved.getName(),
                AuditAction.CREATED, userId, null, AuditSnapshotMapper.fromEnvironment(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public EnvironmentResponse update(UUID environmentId, UUID userId, UpdateEnvironmentRequest request) {
        Environment env = environmentRepository.findById(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
        Project project = env.getProject();
        UUID projectId = project.getId();
        projectAccessHelper.requireEditor(projectId, userId);
        var before = AuditSnapshotMapper.fromEnvironment(env);

        if (request.getName() != null && !request.getName().isBlank()) {
            String newName = request.getName().trim();
            if (!newName.equals(env.getName()) && environmentRepository.existsByProjectIdAndName(projectId, newName)) {
                throw new BadRequestException("Environment with this name already exists in the project");
            }
            env.setName(newName);
        }
        if (request.getDescription() != null) {
            env.setDescription(request.getDescription());
        }
        if (request.getVariables() != null) {
            env.setVariables(request.getVariables());
        }
        if (request.getDisabledVariables() != null) {
            env.setDisabledVariables(sanitizeDisabledVariables(request.getDisabledVariables(), env.getVariables()));
        } else if (request.getVariables() != null) {
            // Drop any disabled keys that were deleted from variables.
            env.setDisabledVariables(sanitizeDisabledVariables(env.getDisabledVariables(), env.getVariables()));
        }
        if (request.getIsDefault() != null) {
            if (Boolean.TRUE.equals(request.getIsDefault())) {
                clearExistingDefault(projectId);
            }
            env.setDefault(request.getIsDefault());
        }

        Environment saved = environmentRepository.save(env);
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                projectId, AuditEntityType.ENVIRONMENT, saved.getId(), saved.getName(),
                AuditAction.UPDATED, userId, before, AuditSnapshotMapper.fromEnvironment(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(UUID environmentId, UUID userId) {
        Environment env = environmentRepository.findById(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
        Project project = env.getProject();
        projectAccessHelper.requireEditor(project.getId(), userId);
        var before = AuditSnapshotMapper.fromEnvironment(env);
        String name = env.getName();

        environmentRepository.delete(env);

        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.ENVIRONMENT, environmentId, name,
                AuditAction.DELETED, userId, before, null
        );
    }

    private void clearExistingDefault(UUID projectId) {
        environmentRepository.findByProjectIdAndIsDefaultTrue(projectId)
                .ifPresent(existing -> {
                    existing.setDefault(false);
                    environmentRepository.save(existing);
                });
    }

    private List<String> sanitizeDisabledVariables(List<String> requested, Map<String, Object> vars) {
        if (requested == null || requested.isEmpty() || vars == null || vars.isEmpty()) {
            return new ArrayList<>();
        }
        LinkedHashSet<String> cleaned = new LinkedHashSet<>();
        for (String key : requested) {
            if (key == null) continue;
            String trimmed = key.trim();
            if (!trimmed.isEmpty() && vars.containsKey(trimmed)) {
                cleaned.add(trimmed);
            }
        }
        return new ArrayList<>(cleaned);
    }

    private EnvironmentResponse toResponse(Environment env) {
        return EnvironmentResponse.builder()
                .id(env.getId())
                .projectId(env.getProject().getId())
                .name(env.getName())
                .description(env.getDescription())
                .variables(env.getVariables())
                .disabledVariables(env.getDisabledVariables() != null ? env.getDisabledVariables() : List.of())
                .isDefault(env.isDefault())
                .createdAt(env.getCreatedAt())
                .updatedAt(env.getUpdatedAt())
                .build();
    }
}
