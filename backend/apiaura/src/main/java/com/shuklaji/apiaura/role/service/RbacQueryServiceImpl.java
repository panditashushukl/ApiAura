package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.exception.UnauthorizedException;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.role.dto.response.RbacContextResponse;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RbacQueryServiceImpl implements RbacQueryService {

    private final MemberRoleRepository memberRoleRepository;
    private final PermissionRepository permissionRepository;

    @Override
    public RbacContextResponse getCurrentUserContext() {
        UserPrincipal principal = SecurityUtils.getCurrentPrincipal()
                .orElseThrow(() -> new UnauthorizedException("Authentication required"));

        return RbacContextResponse.builder()
                .userId(principal.getUserId())
                .email(principal.getEmail())
                .organizationId(principal.getOrganizationId())
                .roles(principal.getRoles())
                .permissions(principal.getPermissions())
                .build();
    }

    @Override
    public boolean hasPermission(UUID userId, UUID organizationId, String permissionCode) {
        if (userId == null || organizationId == null || !StringUtils.hasText(permissionCode)) {
            return false;
        }

        List<MemberRole> roles = memberRoleRepository.findByUserIdAndOrganizationIdWithRole(userId, organizationId);
        boolean isSuperAdmin = roles.stream()
                .anyMatch(mr -> mr.getRole() != null && "SUPER_ADMIN".equalsIgnoreCase(mr.getRole().getCode()));
        if (isSuperAdmin) {
            return true;
        }

        String normalizedCode = permissionCode.trim();
        return permissionRepository.findAllByUserIdAndOrganizationIdAndMemberStatus(
                        userId,
                        organizationId,
                        OrganizationMemberStatus.ACTIVE
                ).stream()
                .anyMatch(permission -> permission != null
                        && normalizedCode.equalsIgnoreCase(permission.getCode()));
    }
}
