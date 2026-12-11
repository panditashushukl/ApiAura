package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Centralized multi-tenant RBAC authorization and scope resolution policy.
 * Enforces tenant isolation and prevents privilege escalation across all RBAC services.
 */
@Component
@RequiredArgsConstructor
public class RbacAccessGuard {

    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";
    private static final String ADMIN_CODE = "ADMIN";
    private static final Set<String> MANAGEMENT_PERMISSIONS = Set.of(
            "role:create",
            "role:update",
            "role:delete",
            "role:assign",
            "user:update",
            "*"
    );

    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final PermissionRepository permissionRepository;

    public boolean isSuperAdmin() {
        return SecurityUtils.isSuperAdmin();
    }

    public UUID requireCurrentUserId() {
        return SecurityUtils.getCurrentUserId();
    }

    public boolean isSelf(UUID userId) {
        return userId != null && SecurityUtils.getAuthentication()
                .map(auth -> {
                    if (auth.getPrincipal() instanceof UserPrincipal principal) {
                        return userId.equals(principal.getUserId());
                    }
                    return userId.toString().equals(auth.getName());
                })
                .orElse(false);
    }

    public UUID resolveTargetOrganizationId(UUID explicitOrganizationId) {
        if (explicitOrganizationId != null) {
            return explicitOrganizationId;
        }
        return SecurityUtils.getCurrentOrganizationId()
                .or(() -> findFallbackActiveOrganizationId(requireCurrentUserId()))
                .orElseThrow(() -> new BadRequestException(
                        "An active organization context or explicit organizationId is required"
                ));
    }

    public UUID resolveOrganizationIdForMemberTarget(UUID explicitOrganizationId, UUID targetUserId) {
        if (explicitOrganizationId != null) {
            return explicitOrganizationId;
        }
        return SecurityUtils.getCurrentOrganizationId()
                .or(() -> findFallbackActiveOrganizationId(targetUserId))
                .orElseThrow(() -> new BadRequestException(
                        "Target user does not belong to an active organization; please specify organizationId"
                ));
    }

    public Organization requireActiveOrganization(UUID organizationId) {
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + organizationId));
        if (organization.getStatus() != OrganizationStatus.ACTIVE) {
            throw new BadRequestException("Organization is not active: " + organizationId);
        }
        return organization;
    }

    public void assertCanReadOrganization(UUID organizationId) {
        if (isSuperAdmin()) {
            return;
        }
        UUID currentUserId = requireCurrentUserId();
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + organizationId));

        if (isOwner(organization, currentUserId)) {
            return;
        }

        boolean isActiveMember = organizationMemberRepository.existsByOrganizationIdAndUserIdAndStatus(
                organizationId,
                currentUserId,
                OrganizationMemberStatus.ACTIVE
        );
        if (!isActiveMember) {
            throw new AccessDeniedException(
                    "Access denied: active membership in organization " + organizationId + " is required"
            );
        }
    }

    public void assertCanManageOrganization(UUID organizationId) {
        if (isSuperAdmin()) {
            return;
        }
        UUID currentUserId = requireCurrentUserId();
        Organization organization = organizationRepository.findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization not found: " + organizationId));

        if (isOwner(organization, currentUserId)) {
            return;
        }

        OrganizationMember membership = organizationMemberRepository
                .findByOrganizationIdAndUserIdAndStatus(organizationId, currentUserId, OrganizationMemberStatus.ACTIVE)
                .orElseThrow(() -> new AccessDeniedException(
                        "Access denied: active membership in organization " + organizationId + " is required"
                ));

        List<MemberRole> actorRoles = memberRoleRepository.findByMemberIdWithRole(membership.getId());
        boolean hasAdminRole = actorRoles.stream()
                .map(MemberRole::getRole)
                .filter(role -> role != null && role.getCode() != null)
                .anyMatch(role -> ADMIN_CODE.equalsIgnoreCase(role.getCode())
                        || SUPER_ADMIN_CODE.equalsIgnoreCase(role.getCode()));
        if (hasAdminRole) {
            return;
        }

        boolean hasManagePermission = permissionRepository.findAllByMemberId(membership.getId()).stream()
                .anyMatch(permission -> permission != null
                        && permission.getCode() != null
                        && MANAGEMENT_PERMISSIONS.contains(permission.getCode().toLowerCase()));
        if (!hasManagePermission) {
            throw new AccessDeniedException(
                    "Access denied: administrative privileges are required for organization " + organizationId
            );
        }
    }

    public void assertCanReadRole(Role role) {
        if (role.isSystemRole() || isSuperAdmin()) {
            return;
        }
        if (role.getOrganization() == null) {
            throw new AccessDeniedException("Access denied: cannot inspect unscoped role");
        }
        assertCanReadOrganization(role.getOrganization().getId());
    }

    public void assertCanManageRole(Role role) {
        if (role.isSystemRole()) {
            if (!isSuperAdmin()) {
                throw new AccessDeniedException("Only a Super Administrator can modify system roles");
            }
            return;
        }
        if (role.getOrganization() == null) {
            throw new AccessDeniedException("Cannot manage role without organization scope");
        }
        assertCanManageOrganization(role.getOrganization().getId());
    }

    public void assertCanAssignOrRevokeRole(Role role, UUID targetOrganizationId) {
        if (SUPER_ADMIN_CODE.equalsIgnoreCase(role.getCode()) && !isSuperAdmin()) {
            throw new AccessDeniedException("Only a Super Administrator can assign or revoke the SUPER_ADMIN role");
        }
        if (!role.isSystemRole()) {
            if (role.getOrganization() == null || !role.getOrganization().getId().equals(targetOrganizationId)) {
                throw new BadRequestException(
                        "Role " + role.getCode() + " does not belong to organization " + targetOrganizationId
                );
            }
        }
    }

    private java.util.Optional<UUID> findFallbackActiveOrganizationId(UUID userId) {
        return organizationMemberRepository.findByUserIdAndDefaultOrganizationTrue(userId)
                .filter(m -> m.getStatus() == OrganizationMemberStatus.ACTIVE
                        && m.getOrganization() != null
                        && m.getOrganization().getStatus() == OrganizationStatus.ACTIVE)
                .map(m -> m.getOrganization().getId())
                .or(() -> organizationMemberRepository.findByUserIdAndStatus(userId, OrganizationMemberStatus.ACTIVE)
                        .stream()
                        .filter(m -> m.getOrganization() != null
                                && m.getOrganization().getStatus() == OrganizationStatus.ACTIVE)
                        .map(m -> m.getOrganization().getId())
                        .findFirst());
    }

    private boolean isOwner(Organization organization, UUID userId) {
        return organization.getOwner() != null && organization.getOwner().getId().equals(userId);
    }
}
