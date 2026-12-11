package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.entity.RolePermission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.permission.repository.RolePermissionRepository;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.RoleRepository;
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
public class RolePermissionServiceImpl implements RolePermissionService {

    private final RoleRepository roleRepository;
    private final PermissionRepository permissionRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final RbacAccessGuard rbacAccessGuard;

    @Override
    public List<PermissionResponse> getRolePermissions(UUID roleId) {
        Role role = findRoleWithOrganization(roleId);
        rbacAccessGuard.assertCanReadRole(role);

        return rolePermissionRepository.findByRoleIdWithPermission(roleId).stream()
                .map(RolePermission::getPermission)
                .filter(p -> p != null && !PermissionResponse.isWildcard(p))
                .map(PermissionResponse::from)
                .sorted(Comparator.comparing(PermissionResponse::getCode, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @Override
    @Transactional
    public void grantPermission(UUID roleId, UUID permissionId) {
        Role role = findRoleWithOrganization(roleId);
        rbacAccessGuard.assertCanManageRole(role);

        Permission permission = permissionRepository.findById(permissionId)
                .orElseThrow(() -> new ResourceNotFoundException("Permission not found: " + permissionId));
        if (PermissionResponse.isWildcard(permission)) {
            throw new BadRequestException("Wildcard permissions cannot be assigned to roles");
        }

        if (rolePermissionRepository.existsByRoleIdAndPermissionId(roleId, permissionId)) {
            throw new BadRequestException("Permission is already assigned to role");
        }

        RolePermission rolePermission = new RolePermission();
        rolePermission.setRole(role);
        rolePermission.setPermission(permission);
        rolePermissionRepository.save(rolePermission);
    }

    @Override
    @Transactional
    public void revokePermission(UUID roleId, UUID permissionId) {
        Role role = findRoleWithOrganization(roleId);
        rbacAccessGuard.assertCanManageRole(role);

        if (!rolePermissionRepository.existsByRoleIdAndPermissionId(roleId, permissionId)) {
            throw new ResourceNotFoundException("Permission assignment not found");
        }

        rolePermissionRepository.deleteByRoleIdAndPermissionId(roleId, permissionId);
    }

    @Override
    @Transactional
    public List<PermissionResponse> setRolePermissions(UUID roleId, List<UUID> permissionIds) {
        Role role = findRoleWithOrganization(roleId);
        rbacAccessGuard.assertCanManageRole(role);
        return replaceRolePermissionsInternal(role, permissionIds);
    }

    @Transactional
    List<PermissionResponse> replaceRolePermissionsInternal(Role role, List<UUID> permissionIds) {
        Set<UUID> targetIds = new LinkedHashSet<>();
        if (permissionIds != null) {
            for (UUID permissionId : permissionIds) {
                if (permissionId == null) {
                    throw new BadRequestException("permissionIds must not contain null entries");
                }
                targetIds.add(permissionId);
            }
        }
        Map<UUID, Permission> resolvedPermissions = loadAndValidatePermissions(targetIds);

        List<RolePermission> existing = rolePermissionRepository.findByRoleIdWithPermission(role.getId());
        Set<UUID> existingPermissionIds = new LinkedHashSet<>();

        for (RolePermission rp : existing) {
            UUID existingPermId = rp.getPermission().getId();
            if (!targetIds.contains(existingPermId)) {
                rolePermissionRepository.delete(rp);
            } else {
                existingPermissionIds.add(existingPermId);
            }
        }

        List<RolePermission> toInsert = new ArrayList<>();
        for (UUID targetId : targetIds) {
            if (!existingPermissionIds.contains(targetId)) {
                RolePermission rp = new RolePermission();
                rp.setRole(role);
                rp.setPermission(resolvedPermissions.get(targetId));
                toInsert.add(rp);
            }
        }
        if (!toInsert.isEmpty()) {
            rolePermissionRepository.saveAll(toInsert);
        }

        return targetIds.stream()
                .map(resolvedPermissions::get)
                .map(PermissionResponse::from)
                .sorted(Comparator.comparing(PermissionResponse::getCode, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    private Map<UUID, Permission> loadAndValidatePermissions(Set<UUID> permissionIds) {
        if (permissionIds.isEmpty()) {
            return Map.of();
        }
        List<Permission> found = permissionRepository.findAllById(permissionIds);
        Map<UUID, Permission> byId = found.stream()
                .collect(Collectors.toMap(Permission::getId, Function.identity()));

        for (UUID id : permissionIds) {
            Permission permission = byId.get(id);
            if (permission == null) {
                throw new ResourceNotFoundException("Permission not found: " + id);
            }
            if (PermissionResponse.isWildcard(permission)) {
                throw new BadRequestException("Wildcard permissions cannot be assigned to roles");
            }
        }
        return byId;
    }

    private Role findRoleWithOrganization(UUID roleId) {
        return roleRepository.findByIdWithOrganization(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleId));
    }
}
