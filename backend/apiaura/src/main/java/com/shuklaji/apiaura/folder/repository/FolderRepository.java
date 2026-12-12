package com.shuklaji.apiaura.folder.repository;

import com.shuklaji.apiaura.folder.entity.Folder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface FolderRepository extends JpaRepository<Folder, UUID> {

    List<Folder> findAllByProjectIdOrderBySortOrderAsc(UUID projectId);

    List<Folder> findAllByProjectIdAndParentFolderIsNullOrderBySortOrderAsc(UUID projectId);

    List<Folder> findAllByParentFolderIdOrderBySortOrderAsc(UUID parentFolderId);
}
