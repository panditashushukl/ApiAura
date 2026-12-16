package com.shuklaji.apiaura.ai.dto.response;

import com.shuklaji.apiaura.ai.enums.AiSessionStatus;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Getter
@Builder
public class AiSessionResponse {
    private UUID id;
    private UUID projectId;
    private UUID environmentId;
    private String title;
    private AiSessionStatus status;
    private Instant createdAt;
    private Instant updatedAt;
    private List<AiMessageResponse> messages;
    private List<AiActionResponse> actions;
}
