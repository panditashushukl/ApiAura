package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.role.dto.response.MemberRoleResponse;
import com.shuklaji.apiaura.role.dto.response.RoleResponse;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberRoleServiceImpl implements MemberRoleService {

    private final OrganizationMemberRepository organizationMemberRepository;
    private final RoleRepository roleRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final PermissionRepository permissionRepository;
    private final UserRepository userRepository;
    private final RbacAccessGuard rbacAccessGuard;

    @Override
    @Transactional
    public MemberRoleResponse assignRole(UUID organizationId, UUID userId, UUID roleId) {
        rbacAccessGuard.assertCanManageOrganization(organizationId);
        rbacAccessGuard.requireActiveOrganization(organizationId);

        OrganizationMember member = requireMember(organizationId, userId);
        ensureAssignableMemberStatus(member);

        Role role = requireRoleWithOrganization(roleId);
        rbacAccessGuard.assertCanAssignOrRevokeRole(role, organizationId);

        if (memberRoleRepository.existsByMemberIdAndRoleId(member.getId(), roleId)) {
            throw new BadRequestException("Role is already assigned to this organization member");
        }

        MemberRole memberRole = new MemberRole();
        memberRole.setMember(member);
        memberRole.setRole(role);
        memberRole.setAssignedBy(resolveActorReference());

        MemberRole saved = memberRoleRepository.save(memberRole);
        return MemberRoleResponse.from(saved);
    }

    @Override
    @Transactional
    public void removeRole(UUID organizationId, UUID userId, UUID roleId) {
        rbacAccessGuard.assertCanManageOrganization(organizationId);

        OrganizationMember member = requireMember(organizationId, userId);
        Role role = requireRoleWithOrganization(roleId);
        rbacAccessGuard.assertCanAssignOrRevokeRole(role, organizationId);

        if (!memberRoleRepository.existsByMemberIdAndRoleId(member.getId(), roleId)) {
            throw new ResourceNotFoundException("Role assignment not found for member");
        }

        memberRoleRepository.deleteByMemberIdAndRoleId(member.getId(), roleId);
    }

    @Override
    @Transactional
    public List<RoleResponse> setMemberRoles(UUID organizationId, UUID userId, List<UUID> roleIds) {
        rbacAccessGuard.assertCanManageOrganization(organizationId);
        rbacAccessGuard.requireActiveOrganization(organizationId);

        OrganizationMember member = requireMember(organizationId, userId);
        ensureAssignableMemberStatus(member);

        Set<UUID> targetRoleIds = new LinkedHashSet<>();
        if (roleIds != null) {
            for (UUID roleId : roleIds) {
                if (roleId == null) {
                    throw new BadRequestException("roleIds must not contain null entries");
                }
                targetRoleIds.add(roleId);
            }
        }
        Map<UUID, Role> targetRoles = loadAndValidateTargetRoles(targetRoleIds, organizationId);

        List<MemberRole> existingAssignments = memberRoleRepository.findByMemberIdWithRole(member.getId());
        Set<UUID> existingRoleIds = new LinkedHashSet<>();

        for (MemberRole assignment : existingAssignments) {
            Role existingRole = assignment.getRole();
            if (!targetRoleIds.contains(existingRole.getId())) {
                rbacAccessGuard.assertCanAssignOrRevokeRole(existingRole, organizationId);
                memberRoleRepository.delete(assignment);
            } else {
                existingRoleIds.add(existingRole.getId());
            }
        }

        User actor = resolveActorReference();
        List<MemberRole> toInsert = new ArrayList<>();
        for (UUID roleId : targetRoleIds) {
            if (!existingRoleIds.contains(roleId)) {
                MemberRole assignment = new MemberRole();
                assignment.setMember(member);
                assignment.setRole(targetRoles.get(roleId));
                assignment.setAssignedBy(actor);
                toInsert.add(assignment);
            }
        }
        if (!toInsert.isEmpty()) {
            memberRoleRepository.saveAll(toInsert);
        }

        return targetRoleIds.stream()
                .map(targetRoles::get)
                .map(RoleResponse::from)
                .toList();
    }

    @Override
    public List<RoleResponse> getMemberRoles(UUID organizationId, UUID userId) {
        rbacAccessGuard.assertCanReadOrganization(organizationId);
        OrganizationMember member = requireMember(organizationId, userId);

        return memberRoleRepository.findByMemberIdWithRole(member.getId()).stream()
                .map(MemberRole::getRole)
                .map(RoleResponse::from)
                .toList();
    }

    @Override
    public List<MemberRoleResponse> getMemberRoleAssignments(UUID organizationId, UUID userId) {
        rbacAccessGuard.assertCanReadOrganization(organizationId);
        OrganizationMember member = requireMember(organizationId, userId);

        return memberRoleRepository.findByMemberIdWithRole(member.getId()).stream()
                .map(MemberRoleResponse::from)
                .toList();
    }

    @Override
    public List<PermissionResponse> getMemberEffectivePermissions(UUID organizationId, UUID userId) {
        rbacAccessGuard.assertCanReadOrganization(organizationId);
        OrganizationMember member = requireMember(organizationId, userId);

        List<MemberRole> memberRoles = memberRoleRepository.findByMemberIdWithRole(member.getId());
        boolean isSuperAdmin = memberRoles.stream()
                .anyMatch(mr -> mr.getRole() != null && "SUPER_ADMIN".equalsIgnoreCase(mr.getRole().getCode()));

        List<Permission> permissions = isSuperAdmin
                ? permissionRepository.findAll()
                : permissionRepository.findAllByMemberId(member.getId());

        return permissions.stream()
                .filter(p -> p != null && !PermissionResponse.isWildcard(p))
                .map(PermissionResponse::from)
                .sorted(Comparator.comparing(PermissionResponse::getCode, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    @Transactional
    public MemberRoleResponse assignRoleForUser(UUID userId, UUID roleId, UUID organizationId) {
        UUID resolvedOrgId = rbacAccessGuard.resolveOrganizationIdForMemberTarget(organizationId, userId);
        return assignRole(resolvedOrgId, userId, roleId);
    }

    @Override
    @Transactional
    public void removeRoleForUser(UUID userId, UUID roleId, UUID organizationId) {
        UUID resolvedOrgId = rbacAccessGuard.resolveOrganizationIdForMemberTarget(organizationId, userId);
        removeRole(resolvedOrgId, userId, roleId);
    }

    @Override
    @Transactional
    public List<RoleResponse> setUserRoles(UUID userId, List<UUID> roleIds, UUID organizationId) {
        UUID resolvedOrgId = rbacAccessGuard.resolveOrganizationIdForMemberTarget(organizationId, userId);
        return setMemberRoles(resolvedOrgId, userId, roleIds);
    }

    @Override
    public List<RoleResponse> getUserRoles(UUID userId, UUID organizationId) {
        UUID resolvedOrgId = rbacAccessGuard.resolveOrganizationIdForMemberTarget(organizationId, userId);
        return getMemberRoles(resolvedOrgId, userId);
    }

    @Override
    public List<PermissionResponse> getUserEffectivePermissions(UUID userId, UUID organizationId) {
        UUID resolvedOrgId = rbacAccessGuard.resolveOrganizationIdForMemberTarget(organizationId, userId);
        return getMemberEffectivePermissions(resolvedOrgId, userId);
    }

    private OrganizationMember requireMember(UUID organizationId, UUID userId) {
        if (!userRepository.existsById(userId)) {
            throw new ResourceNotFoundException("User not found: " + userId);
        }
        return organizationMemberRepository.findByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User " + userId + " is not a member of organization " + organizationId
                ));
    }

    private void ensureAssignableMemberStatus(OrganizationMember member) {
        if (member.getStatus() == OrganizationMemberStatus.SUSPENDED
                || member.getStatus() == OrganizationMemberStatus.INACTIVE) {
            throw new BadRequestException(
                    "Cannot assign roles to a member with status " + member.getStatus()
            );
        }
    }

    private Role requireRoleWithOrganization(UUID roleId) {
        return roleRepository.findByIdWithOrganization(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleId));
    }

    private Map<UUID, Role> loadAndValidateTargetRoles(Set<UUID> roleIds, UUID organizationId) {
        if (roleIds.isEmpty()) {
            return Map.of();
        }
        List<Role> roles = roleRepository.findByIdInWithOrganization(roleIds);
        Map<UUID, Role> byId = roles.stream()
                .collect(Collectors.toMap(Role::getId, Function.identity()));

        for (UUID roleId : roleIds) {
            Role role = byId.get(roleId);
            if (role == null) {
                throw new ResourceNotFoundException("Role not found: " + roleId);
            }
            rbacAccessGuard.assertCanAssignOrRevokeRole(role, organizationId);
        }
        return byId;
    }

    private User resolveActorReference() {
        UUID actorId = rbacAccessGuard.requireCurrentUserId();
        return userRepository.existsById(actorId) ? userRepository.getReferenceById(actorId) : null;
    }
}
