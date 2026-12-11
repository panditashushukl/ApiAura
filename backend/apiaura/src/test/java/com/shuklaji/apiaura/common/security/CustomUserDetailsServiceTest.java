package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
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
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomUserDetailsServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private OrganizationMemberRepository organizationMemberRepository;
    @Mock
    private MemberRoleRepository memberRoleRepository;
    @Mock
    private PermissionRepository permissionRepository;

    @InjectMocks
    private CustomUserDetailsService customUserDetailsService;

    @Test
    void shouldLoadActiveUserWithDefaultOrgRolesAndPermissions() {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        User user = createUser(userId, "dev@apiaura.com", UserStatus.ACTIVE);
        Organization org = createOrganization(orgId, OrganizationStatus.ACTIVE);
        OrganizationMember membership = createMembership(org, user, OrganizationMemberStatus.ACTIVE, true);

        Role adminRole = new Role();
        adminRole.setCode("admin");
        MemberRole memberRole = new MemberRole();
        memberRole.setMember(membership);
        memberRole.setRole(adminRole);

        Permission readPerm = new Permission();
        readPerm.setCode("api:read");

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(organizationMemberRepository.findByUserIdAndDefaultOrganizationTrue(userId))
                .thenReturn(Optional.of(membership));
        when(memberRoleRepository.findByUserIdAndOrganizationIdWithRole(userId, orgId))
                .thenReturn(List.of(memberRole));
        when(permissionRepository.findAllByUserIdAndOrganizationIdAndMemberStatus(
                userId, orgId, OrganizationMemberStatus.ACTIVE))
                .thenReturn(List.of(readPerm));

        UserPrincipal principal = customUserDetailsService.loadUserPrincipalForJwt(userId, null, null);

        assertThat(principal.getUserId()).isEqualTo(userId);
        assertThat(principal.getOrganizationId()).isEqualTo(orgId);
        assertThat(principal.getPassword()).isNull();
        assertThat(principal.getRoles()).containsExactly("ADMIN");
        assertThat(principal.getPermissions()).containsExactly("api:read");
        assertThat(principal.getAuthorities())
                .extracting(a -> a.getAuthority())
                .containsExactlyInAnyOrder("ROLE_ADMIN", "ADMIN", "api:read");
    }

    @Test
    void shouldRejectInactiveOrMissingUser() {
        UUID missingId = UUID.randomUUID();
        when(userRepository.findById(missingId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> customUserDetailsService.loadUserPrincipalForJwt(missingId, null, null))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.USER_NOT_FOUND);

        UUID suspendedId = UUID.randomUUID();
        User suspendedUser = createUser(suspendedId, "suspended@apiaura.com", UserStatus.SUSPENDED);
        when(userRepository.findById(suspendedId)).thenReturn(Optional.of(suspendedUser));

        assertThatThrownBy(() -> customUserDetailsService.loadUserPrincipalForJwt(suspendedId, null, null))
                .isInstanceOf(JwtValidationException.class)
                .extracting(ex -> ((JwtValidationException) ex).getErrorCode())
                .isEqualTo(JwtAuthenticationErrorCode.USER_INACTIVE);
    }

    @Test
    void shouldEnforceExplicitOrganizationMembershipBoundary() {
        UUID userId = UUID.randomUUID();
        UUID forbiddenOrgId = UUID.randomUUID();
        User user = createUser(userId, "member@apiaura.com", UserStatus.ACTIVE);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(organizationMemberRepository.findByOrganizationIdAndUserIdAndStatus(
                forbiddenOrgId, userId, OrganizationMemberStatus.ACTIVE))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> customUserDetailsService.loadUserPrincipalForJwt(userId, forbiddenOrgId, null))
                .isInstanceOf(OrganizationAccessDeniedException.class);
    }

    @Test
    void shouldAssignBaselineRoleUserWhenNoOrganizationMembershipExists() {
        UUID userId = UUID.randomUUID();
        User user = createUser(userId, "new@apiaura.com", UserStatus.ACTIVE);

        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(organizationMemberRepository.findByUserIdAndDefaultOrganizationTrue(userId))
                .thenReturn(Optional.empty());
        when(organizationMemberRepository.findByUserIdAndStatus(userId, OrganizationMemberStatus.ACTIVE))
                .thenReturn(List.of());

        UserPrincipal principal = customUserDetailsService.loadUserPrincipalForJwt(userId, null, null);

        assertThat(principal.getOrganizationId()).isNull();
        assertThat(principal.getAuthorities())
                .extracting(a -> a.getAuthority())
                .containsExactly("ROLE_USER");
    }

    private User createUser(UUID id, String email, UserStatus status) {
        User user = new User();
        user.setId(id);
        user.setName("Test User");
        user.setEmail(email);
        user.setPasswordHash("hashed");
        user.setStatus(status);
        return user;
    }

    private Organization createOrganization(UUID id, OrganizationStatus status) {
        Organization org = new Organization();
        org.setId(id);
        org.setName("Test Org");
        org.setSlug("test-org");
        org.setStatus(status);
        return org;
    }

    private OrganizationMember createMembership(
            Organization org,
            User user,
            OrganizationMemberStatus status,
            boolean isDefault
    ) {
        OrganizationMember member = new OrganizationMember();
        member.setId(UUID.randomUUID());
        member.setOrganization(org);
        member.setUser(user);
        member.setStatus(status);
        member.setDefaultOrganization(isDefault);
        return member;
    }
}
