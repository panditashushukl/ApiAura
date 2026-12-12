package com.shuklaji.apiaura.project.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class ProjectResponse {
    private UUID id;
    private String name;
    private String description;
    private String baseUrl;
    private UUID organizationId;
    private UUID createdBy;
    private Instant createdAt;
    private Instant updatedAt;
}
