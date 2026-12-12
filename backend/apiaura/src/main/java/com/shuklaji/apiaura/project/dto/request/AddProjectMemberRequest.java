package com.shuklaji.apiaura.project.dto.request;

import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class AddProjectMemberRequest {

    @NotNull(message = "User ID is required")
    private UUID userId;

    private ProjectMemberRole role = ProjectMemberRole.MEMBER;
}
