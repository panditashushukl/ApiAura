package com.shuklaji.apiaura.user.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.entity.User;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;

/**
 * Maps {@link User} entities into {@link UserResponse} DTOs using multi-tenant
 * {@link OrganizationMember} memberships, roles, and permissions.
 */
@Component
@RequiredArgsConstructor
public class UserResponseMapper {

    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    private final OrganizationMemberRepository organizationMemberRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final PermissionRepository permissionRepository;

    public UserResponse toResponse(User user, UUID preferredOrganizationId) {
        List<OrganizationMember> activeMemberships = organizationMemberRepository
                .findAllByUserIdWithOrganizationAndUser(user.getId())
                .stream()
                .filter(this::isActiveMemberAndOrg)
                .toList();

        List<UserResponse.UserOrganizationInfo> orgInfos = activeMemberships.stream()
                .map(OrganizationMember::getOrganization)
                .map(org -> UserResponse.UserOrganizationInfo.builder()
                        .id(org.getId())
                        .name(org.getName())
                        .slug(org.getSlug())
                        .build())
                .toList();

        Optional<OrganizationMember> activeMembership = resolveActiveMembership(
                activeMemberships,
                preferredOrganizationId
        );

        UUID activeOrgId = null;
        String activeOrgName = null;
        String activeOrgSlug = null;
        Set<String> roleCodes = new LinkedHashSet<>();
        Set<String> permissionCodes = new TreeSet<>(String.CASE_INSENSITIVE_ORDER);

        if (activeMembership.isPresent()) {
            OrganizationMember member = activeMembership.get();
            Organization org = member.getOrganization();
            activeOrgId = org.getId();
            activeOrgName = org.getName();
            activeOrgSlug = org.getSlug();

            boolean isSuperAdmin = false;
            List<MemberRole> memberRoles = memberRoleRepository.findByMemberIdWithRole(member.getId());
            for (MemberRole mr : memberRoles) {
                if (mr.getRole() != null && StringUtils.hasText(mr.getRole().getCode())) {
                    String code = mr.getRole().getCode().trim().toUpperCase(Locale.ROOT);
                    roleCodes.add(code);
                    if (SUPER_ADMIN_CODE.equals(code)) {
                        isSuperAdmin = true;
                    }
                }
            }

            List<Permission> permissions = isSuperAdmin
                    ? permissionRepository.findAll()
                    : permissionRepository.findAllByMemberId(member.getId());

            for (Permission permission : permissions) {
                if (permission != null
                        && !PermissionResponse.isWildcard(permission)
                        && StringUtils.hasText(permission.getCode())) {
                    permissionCodes.add(permission.getCode().trim());
                }
            }
        }

        return UserResponse.builder()
                .id(user.getId())
                .name(user.getName())
                .email(user.getEmail())
                .mobileNumber(user.getMobileNumber())
                .organizationId(activeOrgId)
                .organizationName(activeOrgName)
                .organizationSlug(activeOrgSlug)
                .organizations(orgInfos)
                .status(user.getStatus())
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .roles(new ArrayList<>(roleCodes))
                .permissions(new ArrayList<>(permissionCodes))
                .build();
    }

    private Optional<OrganizationMember> resolveActiveMembership(
            List<OrganizationMember> activeMemberships,
            UUID preferredOrganizationId
    ) {
        if (activeMemberships.isEmpty()) {
            return Optional.empty();
        }
        if (preferredOrganizationId != null) {
            Optional<OrganizationMember> preferred = activeMemberships.stream()
                    .filter(m -> m.getOrganization().getId().equals(preferredOrganizationId))
                    .findFirst();
            if (preferred.isPresent()) {
                return preferred;
            }
        }
        return activeMemberships.stream()
                .filter(OrganizationMember::isDefaultOrganization)
                .findFirst()
                .or(() -> Optional.of(activeMemberships.get(0)));
    }

    private boolean isActiveMemberAndOrg(OrganizationMember member) {
        return member.getStatus() == OrganizationMemberStatus.ACTIVE
                && member.getOrganization() != null
                && member.getOrganization().getStatus() == OrganizationStatus.ACTIVE;
    }
}
