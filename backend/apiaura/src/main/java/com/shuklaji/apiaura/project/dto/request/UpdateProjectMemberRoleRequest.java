package com.shuklaji.apiaura.project.dto.request;

import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UpdateProjectMemberRoleRequest {

    @NotNull(message = "Project member role is required")
    private ProjectMemberRole role;
}
