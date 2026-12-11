package com.shuklaji.apiaura.organization.dto.response;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import lombok.Builder;
import lombok.Getter;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * External API representation of an {@link OrganizationMember}.
 */
@Getter
@Builder
public class OrganizationMemberResponse {

    private UUID id;
    private UUID organizationId;
    private String organizationName;
    private UUID userId;
    private String userName;
    private String userEmail;
    private OrganizationMemberStatus status;
    private boolean defaultOrganization;
    private UUID invitedByUserId;
    private Instant joinedAt;
    private Instant createdAt;
    private Instant updatedAt;
    private List<String> roles;

    public static OrganizationMemberResponse from(OrganizationMember member) {
        List<String> roleCodes = member.getMemberRoles() == null
                ? List.of()
                : member.getMemberRoles().stream()
                        .map(mr -> mr.getRole() != null && mr.getRole().getCode() != null
                                ? mr.getRole().getCode().toUpperCase(Locale.ROOT)
                                : null)
                        .filter(code -> code != null && !code.isBlank())
                        .distinct()
                        .toList();

        return OrganizationMemberResponse.builder()
                .id(member.getId())
                .organizationId(member.getOrganization().getId())
                .organizationName(member.getOrganization().getName())
                .userId(member.getUser().getId())
                .userName(member.getUser().getName())
                .userEmail(member.getUser().getEmail())
                .status(member.getStatus())
                .defaultOrganization(member.isDefaultOrganization())
                .invitedByUserId(member.getInvitedBy() != null ? member.getInvitedBy().getId() : null)
                .joinedAt(member.getJoinedAt())
                .createdAt(member.getCreatedAt())
                .updatedAt(member.getUpdatedAt())
                .roles(roleCodes)
                .build();
    }
}
