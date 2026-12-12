package com.shuklaji.apiaura.project.dto.response;

import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

@Getter
@Builder
public class ProjectMemberResponse {
    private UUID id;
    private UUID projectId;
    private UUID userId;
    private String userName;
    private String userEmail;
    private ProjectMemberRole role;
    private Instant createdAt;
}
