package com.shuklaji.apiaura.script.service;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.api.repository.ApiEndpointRepository;
import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.audit.util.AuditSnapshotMapper;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.folder.repository.FolderRepository;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import com.shuklaji.apiaura.script.dto.request.CreateScriptRequest;
import com.shuklaji.apiaura.script.dto.request.UpdateScriptRequest;
import com.shuklaji.apiaura.script.dto.response.ScriptResponse;
import com.shuklaji.apiaura.script.entity.Script;
import com.shuklaji.apiaura.script.repository.ScriptRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ScriptServiceImpl implements ScriptService {

    private final ScriptRepository scriptRepository;
    private final FolderRepository folderRepository;
    private final ApiEndpointRepository apiEndpointRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final AuditEventPublisher auditPublisher;

    @Override
    @Transactional(readOnly = true)
    public List<ScriptResponse> getScripts(UUID projectId, UUID folderId, UUID apiId, UUID userId) {
        int count = countNonNull(projectId, folderId, apiId);
        if (count != 1) {
            throw new BadRequestException("Provide exactly one of projectId, folderId, or apiId");
        }

        if (projectId != null) {
            projectAccessHelper.requireMember(projectId, userId);
            return scriptRepository.findAllByProjectId(projectId).stream().map(this::toResponse).toList();
        }
        if (folderId != null) {
            Folder folder = folderRepository.findById(folderId)
                    .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
            projectAccessHelper.requireMember(folder.getProject().getId(), userId);
            return scriptRepository.findAllByFolderId(folderId).stream().map(this::toResponse).toList();
        }
        ApiEndpoint api = apiEndpointRepository.findById(apiId)
                .orElseThrow(() -> new ResourceNotFoundException("API not found"));
        projectAccessHelper.requireMember(api.getFolder().getProject().getId(), userId);
        return scriptRepository.findAllByApiId(apiId).stream().map(this::toResponse).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public ScriptResponse getById(UUID scriptId, UUID userId) {
        Script script = scriptRepository.findById(scriptId)
                .orElseThrow(() -> new ResourceNotFoundException("Script not found"));
        projectAccessHelper.requireMember(resolveProjectId(script), userId);
        return toResponse(script);
    }

    @Override
    @Transactional
    public ScriptResponse create(UUID userId, CreateScriptRequest request) {
        int count = countNonNull(request.getProjectId(), request.getFolderId(), request.getApiId());
        if (count != 1) {
            throw new BadRequestException("Script must belong to exactly one of projectId, folderId, or apiId");
        }

        Script script = new Script();
        if (request.getProjectId() != null) {
            Project project = projectAccessHelper.requireEditor(request.getProjectId(), userId);
            script.setProject(project);
        } else if (request.getFolderId() != null) {
            Folder folder = folderRepository.findById(request.getFolderId())
                    .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
            projectAccessHelper.requireEditor(folder.getProject().getId(), userId);
            script.setFolder(folder);
        } else {
            ApiEndpoint api = apiEndpointRepository.findById(request.getApiId())
                    .orElseThrow(() -> new ResourceNotFoundException("API not found"));
            projectAccessHelper.requireEditor(api.getFolder().getProject().getId(), userId);
            script.setApi(api);
        }

        script.setType(request.getType());
        script.setLanguage(request.getLanguage() != null && !request.getLanguage().isBlank()
                ? request.getLanguage().trim().toUpperCase()
                : "JAVASCRIPT");
        script.setContent(request.getContent());
        script.setEnabled(request.getEnabled() == null || request.getEnabled());

        Script saved = scriptRepository.save(script);
        UUID projectId = resolveProjectId(saved);
        auditPublisher.publishChange(
                null, projectId, AuditEntityType.SCRIPT, saved.getId(), saved.getType().name() + " Script",
                AuditAction.CREATED, userId, null, AuditSnapshotMapper.fromScript(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public ScriptResponse update(UUID scriptId, UUID userId, UpdateScriptRequest request) {
        Script script = scriptRepository.findById(scriptId)
                .orElseThrow(() -> new ResourceNotFoundException("Script not found"));
        UUID projectId = resolveProjectId(script);
        projectAccessHelper.requireEditor(projectId, userId);
        var before = AuditSnapshotMapper.fromScript(script);

        if (request.getType() != null) {
            script.setType(request.getType());
        }
        if (request.getLanguage() != null && !request.getLanguage().isBlank()) {
            script.setLanguage(request.getLanguage().trim().toUpperCase());
        }
        if (request.getContent() != null) {
            script.setContent(request.getContent());
        }
        if (request.getEnabled() != null) {
            script.setEnabled(request.getEnabled());
        }

        Script saved = scriptRepository.save(script);
        auditPublisher.publishChange(
                null, projectId, AuditEntityType.SCRIPT, saved.getId(), saved.getType().name() + " Script",
                AuditAction.UPDATED, userId, before, AuditSnapshotMapper.fromScript(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(UUID scriptId, UUID userId) {
        Script script = scriptRepository.findById(scriptId)
                .orElseThrow(() -> new ResourceNotFoundException("Script not found"));
        UUID projectId = resolveProjectId(script);
        projectAccessHelper.requireEditor(projectId, userId);
        var before = AuditSnapshotMapper.fromScript(script);
        String name = script.getType().name() + " Script";

        scriptRepository.delete(script);

        auditPublisher.publishChange(
                null, projectId, AuditEntityType.SCRIPT, scriptId, name,
                AuditAction.DELETED, userId, before, null
        );
    }

    private int countNonNull(UUID a, UUID b, UUID c) {
        return (a != null ? 1 : 0) + (b != null ? 1 : 0) + (c != null ? 1 : 0);
    }

    private UUID resolveProjectId(Script script) {
        if (script.getProject() != null) {
            return script.getProject().getId();
        }
        if (script.getFolder() != null) {
            return script.getFolder().getProject().getId();
        }
        if (script.getApi() != null) {
            return script.getApi().getFolder().getProject().getId();
        }
        throw new IllegalStateException("Script has no owner");
    }

    private ScriptResponse toResponse(Script script) {
        return ScriptResponse.builder()
                .id(script.getId())
                .projectId(script.getProject() != null ? script.getProject().getId() : null)
                .folderId(script.getFolder() != null ? script.getFolder().getId() : null)
                .apiId(script.getApi() != null ? script.getApi().getId() : null)
                .type(script.getType())
                .language(script.getLanguage())
                .content(script.getContent())
                .enabled(script.isEnabled())
                .createdAt(script.getCreatedAt())
                .updatedAt(script.getUpdatedAt())
                .build();
    }
}
