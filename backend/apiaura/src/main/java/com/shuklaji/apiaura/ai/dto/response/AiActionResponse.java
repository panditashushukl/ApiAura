package com.shuklaji.apiaura.ai.dto.response;

import com.shuklaji.apiaura.ai.enums.AiActionRisk;
import com.shuklaji.apiaura.ai.enums.AiActionStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class AiActionResponse {
    private UUID id;
    private UUID sessionId;
    private UUID messageId;
    private UUID projectId;
    private String toolName;
    private String toolCallId;
    private String resourceType;
    private UUID resourceId;
    private Map<String, Object> actionPayload;
    private AiActionRisk riskLevel;
    private AiActionStatus status;
    private boolean confirmationRequired;
    private Boolean confirmed;
    private UUID confirmedBy;
    private Instant confirmedAt;
    private Map<String, Object> result;
    private String errorMessage;
    private Instant executedAt;
    private Instant createdAt;
}
