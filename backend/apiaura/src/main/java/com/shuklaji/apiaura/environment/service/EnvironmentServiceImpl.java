package com.shuklaji.apiaura.environment.service;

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

import java.util.HashMap;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class EnvironmentServiceImpl implements EnvironmentService {

    private final EnvironmentRepository environmentRepository;
    private final ProjectAccessHelper projectAccessHelper;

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
        env.setVariables(request.getVariables() != null ? request.getVariables() : new HashMap<>());
        env.setDefault(makeDefault);

        return toResponse(environmentRepository.save(env));
    }

    @Override
    @Transactional
    public EnvironmentResponse update(UUID environmentId, UUID userId, UpdateEnvironmentRequest request) {
        Environment env = environmentRepository.findById(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
        UUID projectId = env.getProject().getId();
        projectAccessHelper.requireEditor(projectId, userId);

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
        if (request.getIsDefault() != null) {
            if (Boolean.TRUE.equals(request.getIsDefault())) {
                clearExistingDefault(projectId);
            }
            env.setDefault(request.getIsDefault());
        }

        return toResponse(environmentRepository.save(env));
    }

    @Override
    @Transactional
    public void delete(UUID environmentId, UUID userId) {
        Environment env = environmentRepository.findById(environmentId)
                .orElseThrow(() -> new ResourceNotFoundException("Environment not found"));
        projectAccessHelper.requireEditor(env.getProject().getId(), userId);
        environmentRepository.delete(env);
    }

    private void clearExistingDefault(UUID projectId) {
        environmentRepository.findByProjectIdAndIsDefaultTrue(projectId)
                .ifPresent(existing -> {
                    existing.setDefault(false);
                    environmentRepository.save(existing);
                });
    }

    private EnvironmentResponse toResponse(Environment env) {
        return EnvironmentResponse.builder()
                .id(env.getId())
                .projectId(env.getProject().getId())
                .name(env.getName())
                .description(env.getDescription())
                .variables(env.getVariables())
                .isDefault(env.isDefault())
                .createdAt(env.getCreatedAt())
                .updatedAt(env.getUpdatedAt())
                .build();
    }
}
