package com.shuklaji.apiaura.organization.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.organization.dto.request.AddOrganizationMemberRequest;
import com.shuklaji.apiaura.organization.dto.request.UpdateOrganizationMemberRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationMemberResponse;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import com.shuklaji.apiaura.role.service.MemberRoleService;
import com.shuklaji.apiaura.role.service.RbacAccessGuard;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrganizationMemberServiceImplTest {

    @Mock
    private OrganizationMemberRepository organizationMemberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private MemberRoleService memberRoleService;
    @Mock
    private RbacAccessGuard rbacAccessGuard;

    @InjectMocks
    private OrganizationMemberServiceImpl memberService;

    @Test
    void shouldAddActiveUserWithRequestedRoles() {
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        Organization org = new Organization();
        org.setId(orgId);
        org.setName("Alpha");

        User targetUser = new User();
        targetUser.setId(userId);
        targetUser.setName("Dev");
        targetUser.setEmail("dev@alpha.test");
        targetUser.setStatus(UserStatus.ACTIVE);

        AddOrganizationMemberRequest req = new AddOrganizationMemberRequest();
        req.setUserId(userId);
        req.setRoleIds(List.of(roleId));

        OrganizationMember saved = new OrganizationMember();
        saved.setId(UUID.randomUUID());
        saved.setOrganization(org);
        saved.setUser(targetUser);
        saved.setStatus(OrganizationMemberStatus.ACTIVE);
        saved.setDefaultOrganization(true);

        when(rbacAccessGuard.requireActiveOrganization(orgId)).thenReturn(org);
        when(userRepository.findById(userId)).thenReturn(Optional.of(targetUser));
        when(organizationMemberRepository.existsByOrganizationIdAndUserId(orgId, userId)).thenReturn(false);
        when(organizationMemberRepository.findByUserIdAndDefaultOrganizationTrue(userId)).thenReturn(Optional.empty());
        when(organizationMemberRepository.findByUserId(userId)).thenReturn(List.of());
        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(actorId);
        when(userRepository.existsById(actorId)).thenReturn(false);
        when(organizationMemberRepository.save(any(OrganizationMember.class))).thenReturn(saved);
        when(organizationMemberRepository.findByOrganizationIdAndUserIdWithDetails(orgId, userId))
                .thenReturn(Optional.of(saved));

        OrganizationMemberResponse response = memberService.addMember(orgId, req);

        verify(rbacAccessGuard).assertCanManageOrganization(orgId);
        verify(memberRoleService).setMemberRoles(orgId, userId, List.of(roleId));
        assertThat(response.getUserId()).isEqualTo(userId);
        assertThat(response.isDefaultOrganization()).isTrue();
    }

    @Test
    void shouldPreventSuspendingOrRemovingOrganizationOwner() {
        UUID orgId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();

        User owner = new User();
        owner.setId(ownerId);
        Organization org = new Organization();
        org.setId(orgId);
        org.setOwner(owner);

        OrganizationMember ownerMember = new OrganizationMember();
        ownerMember.setId(UUID.randomUUID());
        ownerMember.setOrganization(org);
        ownerMember.setUser(owner);
        ownerMember.setStatus(OrganizationMemberStatus.ACTIVE);

        when(rbacAccessGuard.requireActiveOrganization(orgId)).thenReturn(org);
        when(organizationMemberRepository.findByOrganizationIdAndUserIdWithDetails(orgId, ownerId))
                .thenReturn(Optional.of(ownerMember));

        UpdateOrganizationMemberRequest suspendReq = new UpdateOrganizationMemberRequest();
        suspendReq.setStatus(OrganizationMemberStatus.SUSPENDED);

        assertThatThrownBy(() -> memberService.updateMember(orgId, ownerId, suspendReq))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("owner");

        assertThatThrownBy(() -> memberService.removeMember(orgId, ownerId))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("transfer organization ownership");
    }
}
