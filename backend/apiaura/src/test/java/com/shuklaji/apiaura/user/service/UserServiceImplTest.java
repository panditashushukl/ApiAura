package com.shuklaji.apiaura.user.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.TokenRevocationValidator;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import com.shuklaji.apiaura.role.service.MemberRoleService;
import com.shuklaji.apiaura.role.service.RbacAccessGuard;
import com.shuklaji.apiaura.user.dto.request.CreateUserRequest;
import com.shuklaji.apiaura.user.dto.request.UpdateProfileRequest;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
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
class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private OrganizationMemberRepository organizationMemberRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private MemberRoleRepository memberRoleRepository;
    @Mock
    private MemberRoleService memberRoleService;
    @Mock
    private RbacAccessGuard rbacAccessGuard;
    @Mock
    private UserResponseMapper userResponseMapper;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private TokenRevocationValidator tokenRevocationValidator;

    @InjectMocks
    private UserServiceImpl userService;

    @Test
    void shouldCreateUserWithEncodedPasswordMembershipAndRole() {
        UUID actorId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID createdUserId = UUID.randomUUID();

        Organization org = new Organization();
        org.setId(orgId);
        org.setName("Alpha");
        org.setStatus(OrganizationStatus.ACTIVE);

        Role devRole = new Role();
        devRole.setId(roleId);
        devRole.setCode("DEVELOPER");
        devRole.setOrganization(org);

        CreateUserRequest req = new CreateUserRequest();
        req.setName("New Dev");
        req.setEmail("DEV@APIAURA.TEST");
        req.setPassword("StrongPass123!");
        req.setOrganizationId(orgId);
        req.setRoleId(roleId);

        when(userRepository.existsByEmailIgnoreCase("dev@apiaura.test")).thenReturn(false);
        when(rbacAccessGuard.requireActiveOrganization(orgId)).thenReturn(org);
        when(roleRepository.findByIdWithOrganization(roleId)).thenReturn(Optional.of(devRole));
        when(passwordEncoder.encode("StrongPass123!")).thenReturn("$2a$encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(createdUserId);
            return u;
        });
        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(actorId);
        when(userRepository.existsById(actorId)).thenReturn(false);
        when(organizationMemberRepository.save(any(OrganizationMember.class))).thenAnswer(inv -> {
            OrganizationMember m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });
        when(userResponseMapper.toResponse(any(User.class), eq(orgId))).thenReturn(
                UserResponse.builder()
                        .id(createdUserId)
                        .name("New Dev")
                        .email("dev@apiaura.test")
                        .organizationId(orgId)
                        .roles(List.of("DEVELOPER"))
                        .build()
        );

        UserResponse res = userService.create(req);

        verify(rbacAccessGuard).assertCanManageOrganization(orgId);
        verify(rbacAccessGuard).assertCanAssignOrRevokeRole(devRole, orgId);
        verify(memberRoleRepository).save(any(MemberRole.class));
        assertThat(res.getEmail()).isEqualTo("dev@apiaura.test");
        assertThat(res.getOrganizationId()).isEqualTo(orgId);
    }

    @Test
    void shouldSwitchDefaultOrganizationInUpdateCurrentProfile() {
        UUID userId = UUID.randomUUID();
        UUID targetOrgId = UUID.randomUUID();

        User user = new User();
        user.setId(userId);
        user.setName("Old Name");
        user.setEmail("me@apiaura.test");
        user.setStatus(UserStatus.ACTIVE);

        Organization targetOrg = new Organization();
        targetOrg.setId(targetOrgId);
        targetOrg.setStatus(OrganizationStatus.ACTIVE);

        OrganizationMember m1 = new OrganizationMember();
        m1.setId(UUID.randomUUID());
        m1.setDefaultOrganization(true);
        OrganizationMember m2 = new OrganizationMember();
        m2.setId(UUID.randomUUID());
        m2.setDefaultOrganization(false);

        UpdateProfileRequest req = new UpdateProfileRequest();
        req.setName("Updated Name");
        req.setOrganizationId(targetOrgId);

        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(rbacAccessGuard.requireActiveOrganization(targetOrgId)).thenReturn(targetOrg);
        when(organizationMemberRepository.findByOrganizationIdAndUserIdAndStatus(
                targetOrgId, userId, OrganizationMemberStatus.ACTIVE))
                .thenReturn(Optional.of(m2));
        when(organizationMemberRepository.findByUserId(userId)).thenReturn(List.of(m1, m2));
        when(userRepository.save(user)).thenReturn(user);
        when(userResponseMapper.toResponse(user, targetOrgId)).thenReturn(
                UserResponse.builder().id(userId).name("Updated Name").organizationId(targetOrgId).build()
        );

        UserResponse res = userService.updateCurrentProfile(req);

        assertThat(m1.isDefaultOrganization()).isFalse();
        assertThat(m2.isDefaultOrganization()).isTrue();
        assertThat(res.getOrganizationId()).isEqualTo(targetOrgId);
    }

    @Test
    void shouldRejectSwitchingProfileToNonMemberOrganization() {
        UUID userId = UUID.randomUUID();
        UUID nonMemberOrgId = UUID.randomUUID();

        User user = new User();
        user.setId(userId);
        Organization org = new Organization();
        org.setId(nonMemberOrgId);
        org.setStatus(OrganizationStatus.ACTIVE);

        UpdateProfileRequest req = new UpdateProfileRequest();
        req.setOrganizationId(nonMemberOrgId);

        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(rbacAccessGuard.requireActiveOrganization(nonMemberOrgId)).thenReturn(org);
        when(organizationMemberRepository.findByOrganizationIdAndUserIdAndStatus(
                nonMemberOrgId, userId, OrganizationMemberStatus.ACTIVE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> userService.updateCurrentProfile(req))
                .isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void shouldChangePasswordAndRevokeTokens() {
        UUID userId = UUID.randomUUID();
        User user = new User();
        user.setId(userId);
        user.setPasswordHash("old-hash");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", "old-hash")).thenReturn(false);
        assertThatThrownBy(() -> userService.changePassword(userId, "wrong", "newPass123"))
                .isInstanceOf(BadRequestException.class);

        when(passwordEncoder.matches("currentPass", "old-hash")).thenReturn(true);
        when(passwordEncoder.encode("newPass123")).thenReturn("new-hash");

        userService.changePassword(userId, "currentPass", "newPass123");

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        verify(tokenRevocationValidator).revokeAllUserTokens(eq(userId), any(Instant.class));
    }

    @Test
    void shouldSuspendUserAndRevokeTokensAndBlockSelfDelete() {
        UUID targetId = UUID.randomUUID();
        User target = new User();
        target.setId(targetId);
        target.setStatus(UserStatus.ACTIVE);

        when(rbacAccessGuard.isSuperAdmin()).thenReturn(true);
        when(userRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(userRepository.save(target)).thenReturn(target);
        when(userResponseMapper.toResponse(eq(target), any()))
                .thenReturn(UserResponse.builder().id(targetId).status(UserStatus.SUSPENDED).build());

        UserResponse updated = userService.updateStatus(targetId, UserStatus.SUSPENDED);
        assertThat(updated.getStatus()).isEqualTo(UserStatus.SUSPENDED);
        verify(tokenRevocationValidator).revokeAllUserTokens(eq(targetId), any(Instant.class));

        when(rbacAccessGuard.isSelf(targetId)).thenReturn(true);
        assertThatThrownBy(() -> userService.delete(targetId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("delete your own");
    }

    @Test
    void shouldReturnPagedUsers() {
        UUID userId = UUID.randomUUID();
        User u = new User();
        u.setId(userId);
        u.setName("Alice");

        when(rbacAccessGuard.isSuperAdmin()).thenReturn(true);
        when(userRepository.searchAll("ali", UserStatus.ACTIVE, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(u), PageRequest.of(0, 10), 1));
        when(userResponseMapper.toResponse(u, null))
                .thenReturn(UserResponse.builder().id(userId).name("Alice").build());

        PageResponse<UserResponse> page = userService.searchPaged(null, UserStatus.ACTIVE, "ali", 0, 10);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent()).extracting(UserResponse::getName).containsExactly("Alice");
    }
}
