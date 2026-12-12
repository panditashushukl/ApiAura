package com.shuklaji.apiaura.api.dto.response;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class ApiEndpointResponse {
    private UUID id;
    private UUID folderId;
    private UUID projectId;
    private String name;
    private String description;
    private HttpMethod method;
    private String url;
    private Map<String, Object> headers;
    private Map<String, Object> queryParams;
    private String body;
    private Map<String, Object> authConfig;
    private Integer sortOrder;
    private Instant createdAt;
    private Instant updatedAt;
}
