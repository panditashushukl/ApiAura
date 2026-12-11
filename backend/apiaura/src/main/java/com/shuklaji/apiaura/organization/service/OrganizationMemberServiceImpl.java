package com.shuklaji.apiaura.organization.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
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
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class OrganizationMemberServiceImpl implements OrganizationMemberService {

    private static final String DEFAULT_MEMBER_ROLE_CODE = "GUEST";

    private final OrganizationMemberRepository organizationMemberRepository;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final MemberRoleService memberRoleService;
    private final RbacAccessGuard rbacAccessGuard;

    @Override
    public List<OrganizationMemberResponse> getMembers(
            UUID organizationId,
            OrganizationMemberStatus status,
            String search
    ) {
        rbacAccessGuard.assertCanReadOrganization(organizationId);
        String lowerSearch = StringUtils.hasText(search) ? search.trim().toLowerCase(Locale.ROOT) : null;

        return organizationMemberRepository.findAllByOrganizationIdWithUserAndRoles(organizationId).stream()
                .filter(member -> status == null || member.getStatus() == status)
                .filter(member -> lowerSearch == null
                        || containsIgnoreCase(member.getUser().getName(), lowerSearch)
                        || containsIgnoreCase(member.getUser().getEmail(), lowerSearch))
                .map(OrganizationMemberResponse::from)
                .toList();
    }

    @Override
    public OrganizationMemberResponse getMember(UUID organizationId, UUID userId) {
        rbacAccessGuard.assertCanReadOrganization(organizationId);
        OrganizationMember member = organizationMemberRepository
                .findByOrganizationIdAndUserIdWithDetails(organizationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User " + userId + " is not a member of organization " + organizationId
                ));
        return OrganizationMemberResponse.from(member);
    }

    @Override
    @Transactional
    public OrganizationMemberResponse addMember(UUID organizationId, AddOrganizationMemberRequest request) {
        rbacAccessGuard.assertCanManageOrganization(organizationId);
        Organization organization = rbacAccessGuard.requireActiveOrganization(organizationId);

        User targetUser = userRepository.findById(request.getUserId())
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + request.getUserId()));
        if (targetUser.getStatus() != UserStatus.ACTIVE) {
            throw new BadRequestException("Only ACTIVE users can be added as organization members");
        }

        if (organizationMemberRepository.existsByOrganizationIdAndUserId(organizationId, targetUser.getId())) {
            throw new BadRequestException("User is already a member of this organization");
        }

        boolean shouldSetDefault = Boolean.TRUE.equals(request.getDefaultOrganization())
                || organizationMemberRepository.findByUserIdAndDefaultOrganizationTrue(targetUser.getId()).isEmpty();
        if (shouldSetDefault) {
            clearDefaultOrganizations(targetUser.getId());
        }

        OrganizationMemberStatus status = request.getStatus() != null
                ? request.getStatus()
                : OrganizationMemberStatus.ACTIVE;

        OrganizationMember member = new OrganizationMember();
        member.setOrganization(organization);
        member.setUser(targetUser);
        member.setStatus(status);
        member.setDefaultOrganization(shouldSetDefault);
        member.setInvitedBy(resolveActorReference());
        if (status == OrganizationMemberStatus.ACTIVE) {
            member.setJoinedAt(Instant.now());
        }

        member = organizationMemberRepository.save(member);

        List<UUID> roleIds = request.getRoleIds();
        if (roleIds != null && !roleIds.isEmpty()) {
            memberRoleService.setMemberRoles(organizationId, targetUser.getId(), roleIds);
        } else {
            roleRepository.findByCodeAndOrganizationIsNull(DEFAULT_MEMBER_ROLE_CODE)
                    .ifPresent(role -> memberRoleService.assignRole(organizationId, targetUser.getId(), role.getId()));
        }

        return OrganizationMemberResponse.from(
                organizationMemberRepository.findByOrganizationIdAndUserIdWithDetails(organizationId, targetUser.getId())
                        .orElse(member)
        );
    }

    @Override
    @Transactional
    public OrganizationMemberResponse updateMember(
            UUID organizationId,
            UUID userId,
            UpdateOrganizationMemberRequest request
    ) {
        rbacAccessGuard.assertCanManageOrganization(organizationId);
        Organization organization = rbacAccessGuard.requireActiveOrganization(organizationId);

        OrganizationMember member = organizationMemberRepository
                .findByOrganizationIdAndUserIdWithDetails(organizationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User " + userId + " is not a member of organization " + organizationId
                ));

        boolean isOwner = organization.getOwner() != null && organization.getOwner().getId().equals(userId);
        if (request.getStatus() != null) {
            if (isOwner && request.getStatus() != OrganizationMemberStatus.ACTIVE) {
                throw new BadRequestException("Organization owner membership must remain ACTIVE");
            }
            member.setStatus(request.getStatus());
            if (request.getStatus() == OrganizationMemberStatus.ACTIVE && member.getJoinedAt() == null) {
                member.setJoinedAt(Instant.now());
            }
        }

        if (request.getDefaultOrganization() != null) {
            if (Boolean.TRUE.equals(request.getDefaultOrganization())) {
                clearDefaultOrganizations(userId);
                member.setDefaultOrganization(true);
            } else {
                member.setDefaultOrganization(false);
            }
        }

        organizationMemberRepository.save(member);
        return OrganizationMemberResponse.from(
                organizationMemberRepository.findByOrganizationIdAndUserIdWithDetails(organizationId, userId)
                        .orElse(member)
        );
    }

    @Override
    @Transactional
    public void removeMember(UUID organizationId, UUID userId) {
        rbacAccessGuard.assertCanManageOrganization(organizationId);
        Organization organization = rbacAccessGuard.requireActiveOrganization(organizationId);

        if (organization.getOwner() != null && organization.getOwner().getId().equals(userId)) {
            throw new BadRequestException(
                    "Organization owner cannot be removed; transfer organization ownership first"
            );
        }

        OrganizationMember member = organizationMemberRepository
                .findByOrganizationIdAndUserId(organizationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User " + userId + " is not a member of organization " + organizationId
                ));

        organizationMemberRepository.delete(member);
    }

    private void clearDefaultOrganizations(UUID userId) {
        List<OrganizationMember> memberships = organizationMemberRepository.findByUserId(userId);
        for (OrganizationMember existing : memberships) {
            if (existing.isDefaultOrganization()) {
                existing.setDefaultOrganization(false);
            }
        }
        if (!memberships.isEmpty()) {
            organizationMemberRepository.saveAll(memberships);
        }
    }

    private User resolveActorReference() {
        UUID actorId = rbacAccessGuard.requireCurrentUserId();
        return userRepository.existsById(actorId) ? userRepository.getReferenceById(actorId) : null;
    }

    private boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }
}
