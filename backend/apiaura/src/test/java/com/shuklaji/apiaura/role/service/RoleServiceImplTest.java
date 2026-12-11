package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.role.dto.request.CreateRoleRequest;
import com.shuklaji.apiaura.role.dto.request.UpdateRoleRequest;
import com.shuklaji.apiaura.role.dto.response.RoleResponse;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RoleServiceImplTest {

    @Mock
    private RoleRepository roleRepository;
    @Mock
    private MemberRoleRepository memberRoleRepository;
    @Mock
    private RbacAccessGuard rbacAccessGuard;
    @Mock
    private RolePermissionServiceImpl rolePermissionService;

    @InjectMocks
    private RoleServiceImpl roleService;

    @Test
    void shouldCreateOrganizationRoleWithInitialPermissions() {
        UUID orgId = UUID.randomUUID();
        UUID permId = UUID.randomUUID();

        Organization org = new Organization();
        org.setId(orgId);
        org.setName("Alpha Org");
        org.setStatus(OrganizationStatus.ACTIVE);

        CreateRoleRequest req = new CreateRoleRequest();
        req.setName("QA Engineer");
        req.setCode("qa_engineer");
        req.setDescription("Runs test suites");
        req.setSystemRole(false);
        req.setPermissionIds(List.of(permId));

        when(rbacAccessGuard.resolveTargetOrganizationId(null)).thenReturn(orgId);
        when(rbacAccessGuard.requireActiveOrganization(orgId)).thenReturn(org);
        when(roleRepository.existsByCodeAndOrganizationId("QA_ENGINEER", orgId)).thenReturn(false);
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> {
            Role saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            return saved;
        });

        Permission perm = new Permission();
        perm.setId(permId);
        perm.setCode("api:read");
        perm.setName("Read APIs");
        when(rolePermissionService.replaceRolePermissionsInternal(any(Role.class), eq(List.of(permId))))
                .thenReturn(List.of(PermissionResponse.from(perm)));

        RoleResponse response = roleService.create(req);

        verify(rbacAccessGuard).assertCanManageOrganization(orgId);
        assertThat(response.getCode()).isEqualTo("QA_ENGINEER");
        assertThat(response.getOrganizationId()).isEqualTo(orgId);
        assertThat(response.getPermissions()).extracting(PermissionResponse::getCode).containsExactly("api:read");
    }

    @Test
    void shouldRejectNonSuperAdminCreatingSystemRole() {
        CreateRoleRequest req = new CreateRoleRequest();
        req.setName("Platform Auditor");
        req.setCode("AUDITOR");
        req.setSystemRole(true);

        when(rbacAccessGuard.isSuperAdmin()).thenReturn(false);

        assertThatThrownBy(() -> roleService.create(req))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldRejectSystemRoleWithOrganizationId() {
        CreateRoleRequest req = new CreateRoleRequest();
        req.setName("Platform Auditor");
        req.setCode("AUDITOR");
        req.setSystemRole(true);
        req.setOrganizationId(UUID.randomUUID());

        when(rbacAccessGuard.isSuperAdmin()).thenReturn(true);

        assertThatThrownBy(() -> roleService.create(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("cannot be scoped to an organization");
    }

    @Test
    void shouldPreventDeletingAssignedOrSystemRole() {
        UUID systemRoleId = UUID.randomUUID();
        Role systemRole = new Role();
        systemRole.setId(systemRoleId);
        systemRole.setCode("ADMIN");
        systemRole.setSystemRole(true);

        when(roleRepository.findByIdWithOrganization(systemRoleId)).thenReturn(Optional.of(systemRole));

        assertThatThrownBy(() -> roleService.delete(systemRoleId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("System roles cannot be deleted");

        UUID orgRoleId = UUID.randomUUID();
        Organization org = new Organization();
        org.setId(UUID.randomUUID());
        Role orgRole = new Role();
        orgRole.setId(orgRoleId);
        orgRole.setCode("DEVELOPER");
        orgRole.setSystemRole(false);
        orgRole.setOrganization(org);

        when(roleRepository.findByIdWithOrganization(orgRoleId)).thenReturn(Optional.of(orgRole));
        when(memberRoleRepository.countByRoleId(orgRoleId)).thenReturn(2L);

        assertThatThrownBy(() -> roleService.delete(orgRoleId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("assigned to one or more organization members");
    }

    @Test
    void shouldPreventModifyingSuperAdminSystemRole() {
        UUID superAdminRoleId = UUID.randomUUID();
        Role superAdminRole = new Role();
        superAdminRole.setId(superAdminRoleId);
        superAdminRole.setCode("SUPER_ADMIN");
        superAdminRole.setSystemRole(true);

        when(roleRepository.findByIdWithOrganization(superAdminRoleId)).thenReturn(Optional.of(superAdminRole));

        UpdateRoleRequest req = new UpdateRoleRequest();
        req.setName("Modified");

        assertThatThrownBy(() -> roleService.update(superAdminRoleId, req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("SUPER_ADMIN");
    }
}
