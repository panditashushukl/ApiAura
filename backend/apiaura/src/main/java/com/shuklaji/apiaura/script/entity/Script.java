package com.shuklaji.apiaura.script.entity;

import com.shuklaji.apiaura.api.entity.ApiEndpoint;
import com.shuklaji.apiaura.common.entity.BaseEntity;
import com.shuklaji.apiaura.common.enums.ScriptType;
import com.shuklaji.apiaura.folder.entity.Folder;
import com.shuklaji.apiaura.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
@Entity
@Table(
        name = "scripts",
        indexes = {
                @Index(name = "idx_scripts_project_id", columnList = "project_id"),
                @Index(name = "idx_scripts_folder_id", columnList = "folder_id"),
                @Index(name = "idx_scripts_api_id", columnList = "api_id")
        }
)
public class Script extends BaseEntity {

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id")
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "folder_id")
    private Folder folder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "api_id")
    private ApiEndpoint api;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ScriptType type;

    @Column(nullable = false, length = 30)
    private String language = "JAVASCRIPT";

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(nullable = false)
    private boolean enabled = true;
}
