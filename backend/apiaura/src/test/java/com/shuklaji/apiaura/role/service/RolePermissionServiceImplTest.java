package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.entity.RolePermission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.permission.repository.RolePermissionRepository;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RolePermissionServiceImplTest {

    @Mock
    private RoleRepository roleRepository;
    @Mock
    private PermissionRepository permissionRepository;
    @Mock
    private RolePermissionRepository rolePermissionRepository;
    @Mock
    private RbacAccessGuard rbacAccessGuard;

    @InjectMocks
    private RolePermissionServiceImpl rolePermissionService;

    @Test
    void shouldGrantAndRejectDuplicateOrWildcardPermissions() {
        UUID roleId = UUID.randomUUID();
        UUID permId = UUID.randomUUID();
        Role role = createRole(roleId);

        Permission perm = new Permission();
        perm.setId(permId);
        perm.setCode("api:create");
        perm.setName("Create API");

        when(roleRepository.findByIdWithOrganization(roleId)).thenReturn(Optional.of(role));
        when(permissionRepository.findById(permId)).thenReturn(Optional.of(perm));
        when(rolePermissionRepository.existsByRoleIdAndPermissionId(roleId, permId)).thenReturn(false);

        rolePermissionService.grantPermission(roleId, permId);

        verify(rbacAccessGuard).assertCanManageRole(role);
        verify(rolePermissionRepository).save(any(RolePermission.class));

        UUID wildcardId = UUID.randomUUID();
        Permission wildcard = new Permission();
        wildcard.setId(wildcardId);
        wildcard.setCode("*");
        when(permissionRepository.findById(wildcardId)).thenReturn(Optional.of(wildcard));

        assertThatThrownBy(() -> rolePermissionService.grantPermission(roleId, wildcardId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Wildcard");
    }

    @Test
    void shouldReplaceRolePermissionsInBatch() {
        UUID roleId = UUID.randomUUID();
        UUID oldPermId = UUID.randomUUID();
        UUID newPermId = UUID.randomUUID();
        Role role = createRole(roleId);

        Permission oldPerm = new Permission();
        oldPerm.setId(oldPermId);
        oldPerm.setCode("api:read");
        oldPerm.setName("Read API");

        Permission newPerm = new Permission();
        newPerm.setId(newPermId);
        newPerm.setCode("api:write");
        newPerm.setName("Write API");

        RolePermission existing = new RolePermission();
        existing.setId(UUID.randomUUID());
        existing.setRole(role);
        existing.setPermission(oldPerm);

        when(roleRepository.findByIdWithOrganization(roleId)).thenReturn(Optional.of(role));
        when(permissionRepository.findAllById(Set.of(newPermId))).thenReturn(List.of(newPerm));
        when(rolePermissionRepository.findByRoleIdWithPermission(roleId)).thenReturn(List.of(existing));

        List<PermissionResponse> updated = rolePermissionService.setRolePermissions(roleId, List.of(newPermId));

        verify(rolePermissionRepository).delete(existing);
        verify(rolePermissionRepository).saveAll(any());
        assertThat(updated).extracting(PermissionResponse::getCode).containsExactly("api:write");
    }

    @Test
    void shouldThrowNotFoundWhenRevokingUnassignedPermission() {
        UUID roleId = UUID.randomUUID();
        UUID permId = UUID.randomUUID();
        Role role = createRole(roleId);

        when(roleRepository.findByIdWithOrganization(roleId)).thenReturn(Optional.of(role));
        when(rolePermissionRepository.existsByRoleIdAndPermissionId(roleId, permId)).thenReturn(false);

        assertThatThrownBy(() -> rolePermissionService.revokePermission(roleId, permId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    private Role createRole(UUID roleId) {
        Organization org = new Organization();
        org.setId(UUID.randomUUID());
        Role role = new Role();
        role.setId(roleId);
        role.setCode("DEVELOPER");
        role.setSystemRole(false);
        role.setOrganization(org);
        return role;
    }
}
