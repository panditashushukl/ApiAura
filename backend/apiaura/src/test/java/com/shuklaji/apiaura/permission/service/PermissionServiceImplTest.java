package com.shuklaji.apiaura.permission.service;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.permission.dto.request.CreatePermissionRequest;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.permission.repository.RolePermissionRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PermissionServiceImplTest {

    @Mock
    private PermissionRepository permissionRepository;

    @Mock
    private RolePermissionRepository rolePermissionRepository;

    @InjectMocks
    private PermissionServiceImpl permissionService;

    @Test
    void shouldCreateNormalizedPermission() {
        CreatePermissionRequest req = new CreatePermissionRequest();
        req.setName("Read APIs");
        req.setCode(" API:READ ");
        req.setResource("API");
        req.setAction("READ");
        req.setDescription("Allows reading API specs");

        when(permissionRepository.existsByCodeIgnoreCase("api:read")).thenReturn(false);
        when(permissionRepository.save(any(Permission.class))).thenAnswer(inv -> {
            Permission p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });

        PermissionResponse created = permissionService.create(req);
        assertThat(created.getCode()).isEqualTo("api:read");
        assertThat(created.getResource()).isEqualTo("api");
        assertThat(created.getAction()).isEqualTo("read");
    }

    @Test
    void shouldRejectDuplicatePermissionCode() {
        CreatePermissionRequest req = new CreatePermissionRequest();
        req.setName("Read APIs");
        req.setCode("api:read");
        req.setResource("api");
        req.setAction("read");

        when(permissionRepository.existsByCodeIgnoreCase("api:read")).thenReturn(true);

        assertThatThrownBy(() -> permissionService.create(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void shouldFilterWildcardAndSupportSearchInGetAll() {
        Permission wildcard = createPermission("*", "*", "*", "Wildcard");
        Permission apiRead = createPermission("api:read", "api", "read", "Read APIs");
        Permission roleRead = createPermission("role:read", "role", "read", "Read Roles");

        when(permissionRepository.findAllByOrderByResourceAscActionAsc())
                .thenReturn(List.of(wildcard, apiRead, roleRead));

        List<PermissionResponse> results = permissionService.getAll(null, "api");
        assertThat(results)
                .extracting(PermissionResponse::getCode)
                .containsExactly("api:read");
    }

    @Test
    void shouldPreventDeletingAssignedPermission() {
        UUID permId = UUID.randomUUID();
        Permission perm = createPermission("api:delete", "api", "delete", "Delete APIs");
        perm.setId(permId);

        when(permissionRepository.findById(permId)).thenReturn(Optional.of(perm));
        when(rolePermissionRepository.existsByPermissionId(permId)).thenReturn(true);

        assertThatThrownBy(() -> permissionService.delete(permId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("assigned to one or more roles");
    }

    @Test
    void shouldHideWildcardPermissionOnGetById() {
        UUID permId = UUID.randomUUID();
        Permission wildcard = createPermission("*", "*", "*", "Wildcard");
        wildcard.setId(permId);

        when(permissionRepository.findById(permId)).thenReturn(Optional.of(wildcard));

        assertThatThrownBy(() -> permissionService.getById(permId))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void shouldDeleteUnassignedPermission() {
        UUID permId = UUID.randomUUID();
        Permission perm = createPermission("api:delete", "api", "delete", "Delete APIs");
        perm.setId(permId);

        when(permissionRepository.findById(permId)).thenReturn(Optional.of(perm));
        when(rolePermissionRepository.existsByPermissionId(permId)).thenReturn(false);

        permissionService.delete(permId);
        verify(permissionRepository).delete(perm);
    }

    private Permission createPermission(String code, String resource, String action, String name) {
        Permission permission = new Permission();
        permission.setId(UUID.randomUUID());
        permission.setCode(code);
        permission.setResource(resource);
        permission.setAction(action);
        permission.setName(name);
        return permission;
    }
}
