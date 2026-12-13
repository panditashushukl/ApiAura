package com.shuklaji.apiaura.project.dto.request;

import com.shuklaji.apiaura.common.enums.ProjectMemberRole;
import lombok.Getter;
import lombok.Setter;

import java.util.UUID;

@Getter
@Setter
public class AddProjectMemberRequest {

    private UUID userId;

    private String email;

    private ProjectMemberRole role = ProjectMemberRole.MEMBER;
}
