package com.shuklaji.apiaura.organization.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.organization.dto.request.CreateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.request.UpdateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationResponse;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import com.shuklaji.apiaura.role.service.RbacAccessGuard;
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

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrganizationServiceImplTest {

    @Mock
    private OrganizationRepository organizationRepository;
    @Mock
    private OrganizationMemberRepository organizationMemberRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private RoleRepository roleRepository;
    @Mock
    private MemberRoleRepository memberRoleRepository;
    @Mock
    private RbacAccessGuard rbacAccessGuard;

    @InjectMocks
    private OrganizationServiceImpl organizationService;

    @Test
    void shouldCreateOrganizationWithOwnerMembershipAndAdminRole() {
        UUID ownerId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID memberId = UUID.randomUUID();
        UUID adminRoleId = UUID.randomUUID();

        User owner = new User();
        owner.setId(ownerId);
        owner.setStatus(UserStatus.ACTIVE);

        Role adminRole = new Role();
        adminRole.setId(adminRoleId);
        adminRole.setCode("ADMIN");
        adminRole.setSystemRole(true);

        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName("Acme Corp");
        req.setSlug(" ACME-CORP ");
        req.setCountry("India");

        when(organizationRepository.existsBySlugIgnoreCase("acme-corp")).thenReturn(false);
        when(userRepository.findById(ownerId)).thenReturn(Optional.of(owner));
        when(organizationRepository.save(any(Organization.class))).thenAnswer(inv -> {
            Organization o = inv.getArgument(0);
            o.setId(orgId);
            return o;
        });
        when(organizationMemberRepository.findByUserId(ownerId)).thenReturn(List.of());
        when(organizationMemberRepository.findByOrganizationIdAndUserId(orgId, ownerId))
                .thenReturn(Optional.empty());
        when(organizationMemberRepository.save(any(OrganizationMember.class))).thenAnswer(inv -> {
            OrganizationMember m = inv.getArgument(0);
            m.setId(memberId);
            return m;
        });
        when(roleRepository.findByCodeAndOrganizationIsNull("ADMIN")).thenReturn(Optional.of(adminRole));
        when(memberRoleRepository.existsByMemberIdAndRoleId(memberId, adminRoleId)).thenReturn(false);

        OrganizationResponse response = organizationService.create(ownerId, req);

        assertThat(response.getSlug()).isEqualTo("acme-corp");
        assertThat(response.getCountry()).isEqualTo("India");
        assertThat(response.getStatus()).isEqualTo(OrganizationStatus.ACTIVE);
        verify(memberRoleRepository).save(any(MemberRole.class));
    }

    @Test
    void shouldRejectDuplicateSlugOnCreate() {
        CreateOrganizationRequest req = new CreateOrganizationRequest();
        req.setName("Acme");
        req.setSlug("acme");

        when(organizationRepository.existsBySlugIgnoreCase("acme")).thenReturn(true);

        assertThatThrownBy(() -> organizationService.create(UUID.randomUUID(), req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already exists");
    }

    @Test
    void shouldTransferOwnershipAndProvisionNewOwnerMembership() {
        UUID orgId = UUID.randomUUID();
        UUID oldOwnerId = UUID.randomUUID();
        UUID newOwnerId = UUID.randomUUID();

        User oldOwner = new User();
        oldOwner.setId(oldOwnerId);
        oldOwner.setStatus(UserStatus.ACTIVE);

        User newOwner = new User();
        newOwner.setId(newOwnerId);
        newOwner.setStatus(UserStatus.ACTIVE);

        Organization org = new Organization();
        org.setId(orgId);
        org.setName("Acme");
        org.setSlug("acme");
        org.setOwner(oldOwner);
        org.setStatus(OrganizationStatus.ACTIVE);

        UpdateOrganizationRequest req = new UpdateOrganizationRequest();
        req.setLegalName("Acme Systems Pvt Ltd");
        req.setOwnerId(newOwnerId);

        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(rbacAccessGuard.isSuperAdmin()).thenReturn(false);
        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(oldOwnerId);
        when(userRepository.findById(newOwnerId)).thenReturn(Optional.of(newOwner));
        when(organizationMemberRepository.findByUserId(newOwnerId)).thenReturn(List.of());
        when(organizationMemberRepository.findByOrganizationIdAndUserId(orgId, newOwnerId))
                .thenReturn(Optional.empty());
        when(organizationMemberRepository.save(any(OrganizationMember.class))).thenAnswer(inv -> {
            OrganizationMember m = inv.getArgument(0);
            m.setId(UUID.randomUUID());
            return m;
        });
        when(roleRepository.findByCodeAndOrganizationIsNull("ADMIN")).thenReturn(Optional.empty());
        when(organizationRepository.save(org)).thenReturn(org);

        OrganizationResponse updated = organizationService.update(orgId, req);

        verify(rbacAccessGuard).assertCanManageOrganization(orgId);
        assertThat(updated.getOwnerId()).isEqualTo(newOwnerId);
        assertThat(updated.getLegalName()).isEqualTo("Acme Systems Pvt Ltd");
    }

    @Test
    void shouldAllowOnlyOwnerOrSuperAdminToDeleteOrganization() {
        UUID orgId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID nonOwnerId = UUID.randomUUID();

        User owner = new User();
        owner.setId(ownerId);
        Organization org = new Organization();
        org.setId(orgId);
        org.setOwner(owner);

        when(organizationRepository.findById(orgId)).thenReturn(Optional.of(org));
        when(rbacAccessGuard.isSuperAdmin()).thenReturn(false);
        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(nonOwnerId);

        assertThatThrownBy(() -> organizationService.delete(orgId))
                .isInstanceOf(AccessDeniedException.class);

        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(ownerId);
        organizationService.delete(orgId);
        verify(organizationRepository).delete(org);
    }

    @Test
    void shouldReturnPagedAccessibleOrganizations() {
        UUID userId = UUID.randomUUID();
        Organization org = new Organization();
        org.setId(UUID.randomUUID());
        org.setName("Alpha");
        org.setSlug("alpha");
        org.setStatus(OrganizationStatus.ACTIVE);

        when(rbacAccessGuard.requireCurrentUserId()).thenReturn(userId);
        when(organizationRepository.searchAccessibleByUserId(
                userId, OrganizationMemberStatus.ACTIVE, "alp", OrganizationStatus.ACTIVE, PageRequest.of(0, 10)))
                .thenReturn(new PageImpl<>(List.of(org), PageRequest.of(0, 10), 1));

        PageResponse<OrganizationResponse> page = organizationService.searchPaged(
                false, OrganizationStatus.ACTIVE, "alp", 0, 10);

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent()).extracting(OrganizationResponse::getSlug).containsExactly("alpha");
    }
}
