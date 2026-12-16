package com.shuklaji.apiaura.ai.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class SendAiMessageRequest {

    @NotBlank(message = "Message content is required")
    @Size(max = 16000, message = "Message content must not exceed 16000 characters")
    private String message;

    private UUID environmentId;

    private UUID focusApiId;

    @Size(max = 12000, message = "Execution context summary must not exceed 12000 characters")
    private String lastExecutionSummary;
}
