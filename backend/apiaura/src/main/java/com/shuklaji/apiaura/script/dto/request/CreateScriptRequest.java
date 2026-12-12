package com.shuklaji.apiaura.script.dto.request;

import com.shuklaji.apiaura.common.enums.ScriptType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class CreateScriptRequest {

    private UUID projectId;
    private UUID folderId;
    private UUID apiId;

    @NotNull(message = "Script type is required")
    private ScriptType type;

    @Size(max = 30, message = "Language must be at most 30 characters")
    private String language = "JAVASCRIPT";

    @NotBlank(message = "Script content is required")
    private String content;

    private Boolean enabled = true;
}
