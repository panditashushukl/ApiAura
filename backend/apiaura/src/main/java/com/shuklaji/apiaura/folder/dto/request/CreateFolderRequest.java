package com.shuklaji.apiaura.folder.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class CreateFolderRequest {

    @NotNull(message = "Project ID is required")
    private UUID projectId;

    private UUID parentFolderId;

    @NotBlank(message = "Folder name is required")
    @Size(max = 150, message = "Folder name must be at most 150 characters")
    private String name;

    @Size(max = 500, message = "Description must be at most 500 characters")
    private String description;

    private Integer sortOrder = 0;
}
