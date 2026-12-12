package com.shuklaji.apiaura.folder.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class FolderResponse {
    private UUID id;
    private UUID projectId;
    private UUID parentFolderId;
    private String name;
    private String description;
    private Integer sortOrder;
    private Instant createdAt;
    private Instant updatedAt;
}
