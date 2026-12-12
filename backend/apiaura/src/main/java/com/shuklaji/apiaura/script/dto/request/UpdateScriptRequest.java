package com.shuklaji.apiaura.script.dto.request;

import com.shuklaji.apiaura.common.enums.ScriptType;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateScriptRequest {

    private ScriptType type;

    @Size(max = 30, message = "Language must be at most 30 characters")
    private String language;

    private String content;

    private Boolean enabled;
}
