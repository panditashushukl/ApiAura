package com.shuklaji.apiaura.api.dto.request;

import com.shuklaji.apiaura.common.enums.HttpMethod;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.util.Map;
import java.util.UUID;

@Getter
@Setter
public class UpdateApiEndpointRequest {

    private UUID folderId;

    @Size(max = 150, message = "API name must be at most 150 characters")
    private String name;

    @Size(max = 1000, message = "Description must be at most 1000 characters")
    private String description;

    private HttpMethod method;

    @Size(max = 2000, message = "URL must be at most 2000 characters")
    private String url;

    private Map<String, Object> headers;
    private Map<String, Object> queryParams;
    private String body;
    private Map<String, Object> authConfig;
    private Integer sortOrder;
}
