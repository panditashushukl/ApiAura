package com.shuklaji.apiaura.ai.dto.response;

import com.shuklaji.apiaura.ai.enums.AiMessageRole;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class AiMessageResponse {
    private UUID id;
    private UUID sessionId;
    private AiMessageRole role;
    private String content;
    private String model;
    private Integer tokenCount;
    private List<Map<String, Object>> toolCalls;
    private String traceId;
    private Instant createdAt;
}
