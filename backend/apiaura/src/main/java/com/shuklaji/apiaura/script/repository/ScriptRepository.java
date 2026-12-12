package com.shuklaji.apiaura.script.repository;

import com.shuklaji.apiaura.common.enums.ScriptType;
import com.shuklaji.apiaura.script.entity.Script;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ScriptRepository extends JpaRepository<Script, UUID> {

    List<Script> findAllByProjectId(UUID projectId);

    List<Script> findAllByFolderId(UUID folderId);

    List<Script> findAllByApiId(UUID apiId);

    List<Script> findAllByProjectIdAndTypeAndEnabledTrue(UUID projectId, ScriptType type);

    List<Script> findAllByFolderIdAndTypeAndEnabledTrue(UUID folderId, ScriptType type);

    List<Script> findAllByApiIdAndTypeAndEnabledTrue(UUID apiId, ScriptType type);
}
