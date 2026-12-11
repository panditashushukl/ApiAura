package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.security.SecurityUtils;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.organization.entity.Organization;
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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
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
class MemberRoleServiceImplTest {

    @Mock
    private OrganizationMemberRepository organizationMemberRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private MemberRoleRepository memberRoleRepository;
    @Mock
    private PermissionRepository permissionRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RbacAccessGuard rbacAccessGuard;

    @InjectMocks
    private MemberRoleServiceImpl memberRoleService;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void shouldAssignRoleToActiveOrganizationMember() {
        UUID actorId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();

        Organization org = createOrg(orgId);
        User targetUser = createUser(targetUserId);
        User actor = createUser(actorId);
        OrganizationMember member = createMember(org, targetUser, OrganizationMemberStatus.ACTIVE);
        Role role = createRole(roleId, "DEVELOPER", false, org);

        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(actorId);
        when(userRepository.existsById(targetUserId)).thenReturn(true);
        when(userRepository.existsById(actorId)).thenReturn(true);
        when(userRepository.getReferenceById(actorId)).thenReturn(actor);
        when(organizationMemberRepository.findByOrganizationIdAndUserId(orgId, targetUserId))
                .thenReturn(Optional.of(member));
        when(roleRepository.findByIdWithOrganization(roleId)).thenReturn(Optional.of(role));
        when(memberRoleRepository.existsByMemberIdAndRoleId(member.getId(), roleId)).thenReturn(false);
        when(memberRoleRepository.save(any(MemberRole.class))).thenAnswer(inv -> {
            MemberRole saved = inv.getArgument(0);
            saved.setId(UUID.randomUUID());
            saved.setAssignedAt(Instant.now());
            return saved;
        });

        MemberRoleResponse response = memberRoleService.assignRole(orgId, targetUserId, roleId);

        verify(rbacAccessGuard).assertCanManageOrganization(orgId);
        verify(rbacAccessGuard).assertCanAssignOrRevokeRole(role, orgId);
        assertThat(response.getUserId()).isEqualTo(targetUserId);
        assertThat(response.getOrganizationId()).isEqualTo(orgId);
        assertThat(response.getRoleCode()).isEqualTo("DEVELOPER");
        assertThat(response.getAssignedByUserId()).isEqualTo(actorId);
    }

    @Test
    void shouldRejectRoleAssignmentToSuspendedMember() {
        UUID targetUserId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();

        Organization org = createOrg(orgId);
        User targetUser = createUser(targetUserId);
        OrganizationMember suspended = createMember(org, targetUser, OrganizationMemberStatus.SUSPENDED);

        when(userRepository.existsById(targetUserId)).thenReturn(true);
        when(organizationMemberRepository.findByOrganizationIdAndUserId(orgId, targetUserId))
                .thenReturn(Optional.of(suspended));

        assertThatThrownBy(() -> memberRoleService.assignRole(orgId, targetUserId, roleId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("SUSPENDED");
    }

    @Test
    void shouldSynchronizeMemberRolesInBatch() {
        UUID actorId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID oldRoleId = UUID.randomUUID();
        UUID newRoleId = UUID.randomUUID();

        Organization org = createOrg(orgId);
        User targetUser = createUser(targetUserId);
        OrganizationMember member = createMember(org, targetUser, OrganizationMemberStatus.ACTIVE);
        Role oldRole = createRole(oldRoleId, "VIEWER", false, org);
        Role newRole = createRole(newRoleId, "DEVELOPER", false, org);

        MemberRole existing = new MemberRole();
        existing.setId(UUID.randomUUID());
        existing.setMember(member);
        existing.setRole(oldRole);

        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(actorId);
        when(userRepository.existsById(targetUserId)).thenReturn(true);
        when(userRepository.existsById(actorId)).thenReturn(false);
        when(organizationMemberRepository.findByOrganizationIdAndUserId(orgId, targetUserId))
                .thenReturn(Optional.of(member));
        when(roleRepository.findByIdInWithOrganization(Set.of(newRoleId))).thenReturn(List.of(newRole));
        when(memberRoleRepository.findByMemberIdWithRole(member.getId())).thenReturn(List.of(existing));

        List<RoleResponse> updated = memberRoleService.setMemberRoles(orgId, targetUserId, List.of(newRoleId));

        verify(memberRoleRepository).delete(existing);
        verify(memberRoleRepository).saveAll(any());
        assertThat(updated).extracting(RoleResponse::getCode).containsExactly("DEVELOPER");
    }

    @Test
    void shouldReturnEffectiveMemberPermissionsWithoutWildcard() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        Organization org = createOrg(orgId);
        User user = createUser(userId);
        OrganizationMember member = createMember(org, user, OrganizationMemberStatus.ACTIVE);

        Role devRole = createRole(UUID.randomUUID(), "DEVELOPER", false, org);
        MemberRole mr = new MemberRole();
        mr.setMember(member);
        mr.setRole(devRole);

        Permission wildcard = new Permission();
        wildcard.setCode("*");
        Permission apiRead = new Permission();
        apiRead.setId(UUID.randomUUID());
        apiRead.setCode("api:read");
        apiRead.setName("Read APIs");

        when(userRepository.existsById(userId)).thenReturn(true);
        when(organizationMemberRepository.findByOrganizationIdAndUserId(orgId, userId))
                .thenReturn(Optional.of(member));
        when(memberRoleRepository.findByMemberIdWithRole(member.getId())).thenReturn(List.of(mr));
        when(permissionRepository.findAllByMemberId(member.getId())).thenReturn(List.of(wildcard, apiRead));

        List<PermissionResponse> perms = memberRoleService.getMemberEffectivePermissions(orgId, userId);

        assertThat(perms).extracting(PermissionResponse::getCode).containsExactly("api:read");
    }

    @Test
    void rbacAccessGuardShouldPreventCrossTenantAndSuperAdminEscalation() {
        UUID actorId = UUID.randomUUID();
        UUID orgAlphaId = UUID.randomUUID();
        UUID orgBetaId = UUID.randomUUID();

        UserPrincipal orgAlphaAdmin = new UserPrincipal(
                actorId,
                "admin@alpha.test",
                "Alpha Admin",
                null,
                UserStatus.ACTIVE,
                orgAlphaId,
                Set.of("ADMIN"),
                Set.of("role:assign"),
                Set.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("role:assign"))
        );
        SecurityContextHolder.getContext().setAuthentication(
                UsernamePasswordAuthenticationToken.authenticated(orgAlphaAdmin, null, orgAlphaAdmin.getAuthorities())
        );

        RbacAccessGuard realGuard = new RbacAccessGuard(
                null,
                organizationMemberRepository,
                memberRoleRepository,
                permissionRepository
        );

        Role superAdminRole = createRole(UUID.randomUUID(), "SUPER_ADMIN", true, null);
        assertThatThrownBy(() -> realGuard.assertCanAssignOrRevokeRole(superAdminRole, orgAlphaId))
                .isInstanceOf(AccessDeniedException.class);

        Organization orgBeta = createOrg(orgBetaId);
        Role betaCustomRole = createRole(UUID.randomUUID(), "BETA_DEV", false, orgBeta);
        assertThatThrownBy(() -> realGuard.assertCanAssignOrRevokeRole(betaCustomRole, orgAlphaId))
                .isInstanceOf(BadRequestException.class);
        assertThat(SecurityUtils.isAdmin()).isTrue();
    }

    private Organization createOrg(UUID orgId) {
        Organization org = new Organization();
        org.setId(orgId);
        org.setName("Org " + orgId);
        org.setStatus(OrganizationStatus.ACTIVE);
        return org;
    }

    private User createUser(UUID userId) {
        User user = new User();
        user.setId(userId);
        user.setEmail("user-" + userId + "@apiaura.test");
        user.setName("Test User");
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }

    private OrganizationMember createMember(Organization org, User user, OrganizationMemberStatus status) {
        OrganizationMember member = new OrganizationMember();
        member.setId(UUID.randomUUID());
        member.setOrganization(org);
        member.setUser(user);
        member.setStatus(status);
        return member;
    }

    private Role createRole(UUID id, String code, boolean systemRole, Organization org) {
        Role role = new Role();
        role.setId(id);
        role.setCode(code);
        role.setName(code);
        role.setSystemRole(systemRole);
        role.setOrganization(org);
        return role;
    }
}
