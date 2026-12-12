package com.shuklaji.apiaura.testcase.dto.response;

import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Getter
@Builder
public class TestCaseResponse {
    private UUID id;
    private UUID apiId;
    private String name;
    private String description;
    private Integer expectedStatus;
    private Map<String, Object> assertions;
    private Map<String, Object> inputOverrides;
    private boolean enabled;
    private Instant createdAt;
    private Instant updatedAt;
}
