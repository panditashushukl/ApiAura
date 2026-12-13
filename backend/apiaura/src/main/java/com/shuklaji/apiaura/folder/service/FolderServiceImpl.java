package com.shuklaji.apiaura.folder.service;

import com.shuklaji.apiaura.audit.service.AuditEventPublisher;
import com.shuklaji.apiaura.audit.util.AuditSnapshotMapper;
import com.shuklaji.apiaura.common.enums.AuditAction;
import com.shuklaji.apiaura.common.enums.AuditEntityType;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.folder.dto.request.CreateFolderRequest;
import com.shuklaji.apiaura.folder.dto.request.UpdateFolderRequest;
import com.shuklaji.apiaura.folder.dto.response.FolderResponse;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.folder.repository.FolderRepository;
import com.shuklaji.apiaura.project.entity.Project;
import com.shuklaji.apiaura.project.service.ProjectAccessHelper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class FolderServiceImpl implements FolderService {

    private final FolderRepository folderRepository;
    private final ProjectAccessHelper projectAccessHelper;
    private final AuditEventPublisher auditPublisher;

    @Override
    @Transactional(readOnly = true)
    public List<FolderResponse> getByProject(UUID projectId, UUID userId) {
        projectAccessHelper.requireMember(projectId, userId);
        return folderRepository.findAllByProjectIdOrderBySortOrderAsc(projectId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public FolderResponse getById(UUID folderId, UUID userId) {
        Folder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
        projectAccessHelper.requireMember(folder.getProject().getId(), userId);
        return toResponse(folder);
    }

    @Override
    @Transactional
    public FolderResponse create(UUID userId, CreateFolderRequest request) {
        Project project = projectAccessHelper.requireEditor(request.getProjectId(), userId);

        Folder parent = null;
        if (request.getParentFolderId() != null) {
            parent = folderRepository.findById(request.getParentFolderId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent folder not found"));
            if (!parent.getProject().getId().equals(project.getId())) {
                throw new BadRequestException("Parent folder must belong to the same project");
            }
        }

        Folder folder = new Folder();
        folder.setProject(project);
        folder.setParentFolder(parent);
        folder.setName(request.getName().trim());
        folder.setDescription(request.getDescription());
        folder.setSortOrder(request.getSortOrder() != null ? request.getSortOrder() : 0);

        Folder saved = folderRepository.save(folder);
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.FOLDER, saved.getId(), saved.getName(),
                AuditAction.CREATED, userId, null, AuditSnapshotMapper.fromFolder(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public FolderResponse update(UUID folderId, UUID userId, UpdateFolderRequest request) {
        Folder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
        Project project = folder.getProject();
        UUID projectId = project.getId();
        projectAccessHelper.requireEditor(projectId, userId);
        var before = AuditSnapshotMapper.fromFolder(folder);

        if (request.getParentFolderId() != null) {
            if (request.getParentFolderId().equals(folderId)) {
                throw new BadRequestException("Folder cannot be its own parent");
            }
            Folder parent = folderRepository.findById(request.getParentFolderId())
                    .orElseThrow(() -> new ResourceNotFoundException("Parent folder not found"));
            if (!parent.getProject().getId().equals(projectId)) {
                throw new BadRequestException("Parent folder must belong to the same project");
            }
            folder.setParentFolder(parent);
        }
        if (request.getName() != null && !request.getName().isBlank()) {
            folder.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            folder.setDescription(request.getDescription());
        }
        if (request.getSortOrder() != null) {
            folder.setSortOrder(request.getSortOrder());
        }

        Folder saved = folderRepository.save(folder);
        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                projectId, AuditEntityType.FOLDER, saved.getId(), saved.getName(),
                AuditAction.UPDATED, userId, before, AuditSnapshotMapper.fromFolder(saved)
        );
        return toResponse(saved);
    }

    @Override
    @Transactional
    public void delete(UUID folderId, UUID userId) {
        Folder folder = folderRepository.findById(folderId)
                .orElseThrow(() -> new ResourceNotFoundException("Folder not found"));
        Project project = folder.getProject();
        projectAccessHelper.requireEditor(project.getId(), userId);
        var before = AuditSnapshotMapper.fromFolder(folder);
        String name = folder.getName();

        folderRepository.delete(folder);

        auditPublisher.publishChange(
                project.getOrganization() != null ? project.getOrganization().getId() : null,
                project.getId(), AuditEntityType.FOLDER, folderId, name,
                AuditAction.DELETED, userId, before, null
        );
    }

    private FolderResponse toResponse(Folder folder) {
        return FolderResponse.builder()
                .id(folder.getId())
                .projectId(folder.getProject().getId())
                .parentFolderId(folder.getParentFolder() != null ? folder.getParentFolder().getId() : null)
                .name(folder.getName())
                .description(folder.getDescription())
                .sortOrder(folder.getSortOrder())
                .createdAt(folder.getCreatedAt())
                .updatedAt(folder.getUpdatedAt())
                .build();
    }
}
