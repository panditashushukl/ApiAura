package com.shuklaji.apiaura.ai.dto.request;

import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;

@Getter
@Setter
public class ConfirmAiActionRequest {

    private Map<String, Object> editedPayload;

    @Size(max = 1000, message = "Reason must not exceed 1000 characters")
    private String reason;
}
