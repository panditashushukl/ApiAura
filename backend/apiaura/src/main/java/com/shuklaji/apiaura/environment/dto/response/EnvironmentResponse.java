package com.shuklaji.apiaura.environment.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class EnvironmentResponse {
    private UUID id;
    private UUID projectId;
    private String name;
    private String description;
    private Map<String, Object> variables;
    private List<String> disabledVariables;
    private boolean isDefault;
    private Instant createdAt;
    private Instant updatedAt;
}
