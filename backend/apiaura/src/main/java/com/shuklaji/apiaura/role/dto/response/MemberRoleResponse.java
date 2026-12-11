package com.shuklaji.apiaura.role.dto.response;

import com.shuklaji.apiaura.role.entity.MemberRole;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.UUID;

/**
 * Audit-friendly representation of an organization member's role assignment.
 */
@Getter
@Builder
public class MemberRoleResponse {

    private UUID id;
    private UUID memberId;
    private UUID userId;
    private UUID organizationId;
    private UUID roleId;
    private String roleName;
    private String roleCode;
    private boolean systemRole;
    private Instant assignedAt;
    private UUID assignedByUserId;

    public static MemberRoleResponse from(MemberRole memberRole) {
        return MemberRoleResponse.builder()
                .id(memberRole.getId())
                .memberId(memberRole.getMember().getId())
                .userId(memberRole.getMember().getUser().getId())
                .organizationId(memberRole.getMember().getOrganization().getId())
                .roleId(memberRole.getRole().getId())
                .roleName(memberRole.getRole().getName())
                .roleCode(memberRole.getRole().getCode())
                .systemRole(memberRole.getRole().isSystemRole())
                .assignedAt(memberRole.getAssignedAt())
                .assignedByUserId(memberRole.getAssignedBy() != null ? memberRole.getAssignedBy().getId() : null)
                .build();
    }
}
