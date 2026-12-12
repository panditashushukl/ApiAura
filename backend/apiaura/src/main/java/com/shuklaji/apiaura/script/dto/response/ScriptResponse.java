package com.shuklaji.apiaura.script.dto.response;

import com.shuklaji.apiaura.common.enums.ScriptType;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class ScriptResponse {
    private UUID id;
    private UUID projectId;
    private UUID folderId;
    private UUID apiId;
    private ScriptType type;
    private String language;
    private String content;
    private boolean enabled;
    private Instant createdAt;
    private Instant updatedAt;
}
