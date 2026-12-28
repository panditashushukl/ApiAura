package com.shuklaji.apiaura.common.init;

import com.shuklaji.apiaura.common.config.AdminProperties;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.permission.repository.RolePermissionRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SuperAdminBootstrapInitializerTest {

    @Mock
    private PermissionRepository permissionRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private RolePermissionRepository rolePermissionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private OrganizationMemberRepository organizationMemberRepository;
    @Mock
    private MemberRoleRepository memberRoleRepository;
    @Mock
    private PasswordEncoder passwordEncoder;

    @Test
    void shouldInjectSuperAdminUserOrganizationMembershipAndRole() {
        AdminProperties props = new AdminProperties();
        props.setEmail("ADMIN@APIAURA.COM");
        props.setPassword("SuperSecret123!");
        props.setName("System Admin");

        when(permissionRepository.findByCode(anyString())).thenAnswer(inv -> {
            Permission p = new Permission();
            p.setId(UUID.randomUUID());
            p.setCode(inv.getArgument(0));
            return Optional.of(p);
        });
        when(permissionRepository.findByCodeIn(anyList())).thenReturn(List.of());
        when(roleRepository.findByCodeAndOrganizationIsNull(anyString())).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> {
            Role role = inv.getArgument(0);
            role.setId(UUID.randomUUID());
            return role;
        });
        when(userRepository.findByEmailIgnoreCase("admin@apiaura.com")).thenReturn(Optional.empty());
        when(passwordEncoder.encode("SuperSecret123!")).thenReturn("$2a$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User user = inv.getArgument(0);
            user.setId(UUID.randomUUID());
            return user;
        });
        when(organizationMemberRepository.findByUserId(any())).thenReturn(List.of());
        when(organizationRepository.findBySlugIgnoreCase("apiaura")).thenReturn(Optional.empty());
        when(organizationRepository.save(any(Organization.class))).thenAnswer(inv -> {
            Organization org = inv.getArgument(0);
            org.setId(UUID.randomUUID());
            return org;
        });
        when(organizationMemberRepository.findByOrganizationIdAndUserId(any(), any()))
                .thenReturn(Optional.empty());
        when(organizationMemberRepository.save(any(OrganizationMember.class))).thenAnswer(inv -> {
            OrganizationMember m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });
        when(memberRoleRepository.existsByMemberIdAndRoleId(any(), any())).thenReturn(false);

        SuperAdminBootstrapInitializer initializer = new SuperAdminBootstrapInitializer(
                props,
                permissionRepository,
                roleRepository,
                rolePermissionRepository,
                userRepository,
                organizationRepository,
                organizationMemberRepository,
                memberRoleRepository,
                passwordEncoder
        );

        initializer.seed();

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertThat(userCaptor.getValue().getEmail()).isEqualTo("admin@apiaura.com");
        assertThat(userCaptor.getValue().getStatus()).isEqualTo(UserStatus.ACTIVE);

        ArgumentCaptor<MemberRole> memberRoleCaptor = ArgumentCaptor.forClass(MemberRole.class);
        verify(memberRoleRepository).save(memberRoleCaptor.capture());
        assertThat(memberRoleCaptor.getValue().getRole().getCode()).isEqualTo("SUPER_ADMIN");
    }

    @Test
    void shouldSkipUserCreationWhenCredentialsAreBlank() {
        AdminProperties props = new AdminProperties();
        props.setEmail("");
        props.setPassword("");

        when(permissionRepository.findByCode(anyString())).thenReturn(Optional.empty());
        when(permissionRepository.save(any(Permission.class))).thenAnswer(inv -> {
            Permission p = inv.getArgument(0);
            p.setId(UUID.randomUUID());
            return p;
        });
        when(permissionRepository.findByCodeIn(anyList())).thenReturn(List.of());
        when(roleRepository.findByCodeAndOrganizationIsNull(anyString())).thenReturn(Optional.empty());
        when(roleRepository.save(any(Role.class))).thenAnswer(inv -> {
            Role role = inv.getArgument(0);
            role.setId(UUID.randomUUID());
            return role;
        });

        SuperAdminBootstrapInitializer initializer = new SuperAdminBootstrapInitializer(
                props,
                permissionRepository,
                roleRepository,
                rolePermissionRepository,
                userRepository,
                organizationRepository,
                organizationMemberRepository,
                memberRoleRepository,
                passwordEncoder
        );

        initializer.seed();

        ArgumentCaptor<Permission> permCaptor = ArgumentCaptor.forClass(Permission.class);
        verify(permissionRepository, org.mockito.Mockito.atLeastOnce()).save(permCaptor.capture());
        List<String> seededCodes = permCaptor.getAllValues().stream().map(Permission::getCode).toList();
        assertThat(seededCodes)
                .hasSize(70)
                .noneMatch(code -> code.startsWith("workspace_member:"))
                .contains(
                        "project:create", "project:read", "project:update", "project:delete",
                        "project:import", "project:export",
                        "project_member:create", "project_member:read",
                        "project_member:update", "project_member:delete",
                        "api:execute", "test_case:execute", "workflow:execute",
                        "script:create", "script:read", "script:update", "script:delete",
                        "monitor:create", "monitor:read", "monitor:update", "monitor:delete",
                        "execution_log:read", "execution_log:delete",
                        "audit_log:read", "audit_log:export",
                        "ai:create", "ai:read", "ai:delete", "ai:execute"
                );

        verify(permissionRepository).findByCodeIn(List.of("project:read", "collection:read", "api:read"));
        verify(userRepository, never()).save(any());
        verify(memberRoleRepository, never()).save(any());
    }
}
