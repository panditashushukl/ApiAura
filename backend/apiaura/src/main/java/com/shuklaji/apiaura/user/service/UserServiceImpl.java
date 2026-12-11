package com.shuklaji.apiaura.user.service;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.SecurityUtils;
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
import com.shuklaji.apiaura.user.dto.request.UpdateUserRequest;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class UserServiceImpl implements UserService {

    private static final String DEFAULT_ROLE_CODE = "GUEST";
    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";
    private static final int MAX_PAGE_SIZE = 100;

    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final RoleRepository roleRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final MemberRoleService memberRoleService;
    private final RbacAccessGuard rbacAccessGuard;
    private final UserResponseMapper userResponseMapper;
    private final PasswordEncoder passwordEncoder;
    private final TokenRevocationValidator tokenRevocationValidator;

    @Override
    public UserResponse getCurrentProfile() {
        UUID currentUserId = rbacAccessGuard.requireCurrentUserId();
        User user = findUser(currentUserId);
        UUID activeOrgId = SecurityUtils.getCurrentOrganizationId().orElse(null);
        return userResponseMapper.toResponse(user, activeOrgId);
    }

    @Override
    @Transactional
    public UserResponse updateCurrentProfile(UpdateProfileRequest request) {
        UUID currentUserId = rbacAccessGuard.requireCurrentUserId();
        User user = findUser(currentUserId);

        if (StringUtils.hasText(request.getName())) {
            user.setName(request.getName().trim());
        }
        if (request.getMobileNumber() != null) {
            user.setMobileNumber(trimToNull(request.getMobileNumber()));
        }

        UUID preferredOrgId = SecurityUtils.getCurrentOrganizationId().orElse(null);
        if (request.getOrganizationId() != null) {
            switchDefaultOrganization(user.getId(), request.getOrganizationId());
            preferredOrgId = request.getOrganizationId();
        }

        User saved = userRepository.save(user);
        return userResponseMapper.toResponse(saved, preferredOrgId);
    }

    @Override
    @Transactional
    public UserResponse create(CreateUserRequest request) {
        String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new BadRequestException("Email is already registered: " + normalizedEmail);
        }

        List<UUID> targetOrgIds = resolveCreateOrganizationIds(request);
        for (UUID orgId : targetOrgIds) {
            rbacAccessGuard.assertCanManageOrganization(orgId);
            rbacAccessGuard.requireActiveOrganization(orgId);
        }

        List<UUID> requestedRoleIds = resolveRequestedRoleIds(request.getRoleIds(), request.getRoleId());
        List<Role> rolesToAssign = resolveRolesForCreate(requestedRoleIds);

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(normalizedEmail);
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setMobileNumber(trimToNull(request.getMobileNumber()));
        user.setStatus(request.getStatus() != null ? request.getStatus() : UserStatus.ACTIVE);
        user = userRepository.save(user);

        User actorRef = resolveActorReference();
        UUID primaryOrgId = null;
        boolean firstOrg = true;

        for (UUID orgId : targetOrgIds) {
            Organization org = rbacAccessGuard.requireActiveOrganization(orgId);
            OrganizationMember member = new OrganizationMember();
            member.setOrganization(org);
            member.setUser(user);
            member.setStatus(OrganizationMemberStatus.ACTIVE);
            member.setDefaultOrganization(firstOrg);
            member.setInvitedBy(actorRef);
            member.setJoinedAt(Instant.now());
            member = organizationMemberRepository.save(member);

            if (firstOrg) {
                primaryOrgId = org.getId();
                firstOrg = false;
            }

            assignRolesOnNewMembership(member, rolesToAssign, org.getId(), actorRef);
        }

        return userResponseMapper.toResponse(user, primaryOrgId);
    }

    @Override
    public UserResponse getById(UUID userId) {
        User user = findUser(userId);
        UUID preferredOrgId = resolveVisibleOrganizationContext(user.getId());
        return userResponseMapper.toResponse(user, preferredOrgId);
    }

    @Override
    public UserResponse getByEmail(String email) {
        if (!StringUtils.hasText(email)) {
            throw new BadRequestException("Email must not be blank");
        }
        User user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
        UUID preferredOrgId = resolveVisibleOrganizationContext(user.getId());
        return userResponseMapper.toResponse(user, preferredOrgId);
    }

    @Override
    public List<UserResponse> getAll(UUID organizationId, UserStatus status, String search) {
        String normalizedSearch = trimToNull(search);

        if (organizationId != null) {
            rbacAccessGuard.assertCanReadOrganization(organizationId);
            return filterAndMapUsers(
                    userRepository.findAllByOrganizationId(organizationId),
                    status,
                    normalizedSearch,
                    organizationId
            );
        }

        if (rbacAccessGuard.isSuperAdmin()) {
            return filterAndMapUsers(userRepository.findAll(), status, normalizedSearch, null);
        }

        UUID activeOrgId = rbacAccessGuard.resolveTargetOrganizationId(null);
        rbacAccessGuard.assertCanReadOrganization(activeOrgId);
        return filterAndMapUsers(
                userRepository.findAllByOrganizationId(activeOrgId),
                status,
                normalizedSearch,
                activeOrgId
        );
    }

    @Override
    public PageResponse<UserResponse> searchPaged(
            UUID organizationId,
            UserStatus status,
            String search,
            int page,
            int size
    ) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        PageRequest pageable = PageRequest.of(safePage, safeSize);
        String normalizedSearch = trimToNull(search);

        Page<User> userPage;
        UUID preferredOrgId;

        if (organizationId != null) {
            rbacAccessGuard.assertCanReadOrganization(organizationId);
            preferredOrgId = organizationId;
            userPage = userRepository.searchByOrganizationId(organizationId, normalizedSearch, status, pageable);
        } else if (rbacAccessGuard.isSuperAdmin()) {
            preferredOrgId = null;
            userPage = userRepository.searchAll(normalizedSearch, status, pageable);
        } else {
            preferredOrgId = rbacAccessGuard.resolveTargetOrganizationId(null);
            rbacAccessGuard.assertCanReadOrganization(preferredOrgId);
            userPage = userRepository.searchByOrganizationId(preferredOrgId, normalizedSearch, status, pageable);
        }

        List<UserResponse> content = userPage.getContent().stream()
                .map(user -> userResponseMapper.toResponse(user, preferredOrgId))
                .toList();

        return PageResponse.<UserResponse>builder()
                .content(content)
                .page(userPage.getNumber())
                .size(userPage.getSize())
                .totalElements(userPage.getTotalElements())
                .totalPages(userPage.getTotalPages())
                .first(userPage.isFirst())
                .last(userPage.isLast())
                .build();
    }

    @Override
    public List<UserResponse> getByOrganizationId(UUID organizationId) {
        Organization org = rbacAccessGuard.requireActiveOrganization(organizationId);
        rbacAccessGuard.assertCanReadOrganization(organizationId);

        List<User> users = new ArrayList<>(userRepository.findAllByOrganizationId(organizationId));
        if (org.getOwner() != null && users.stream().noneMatch(u -> u.getId().equals(org.getOwner().getId()))) {
            users.add(0, org.getOwner());
        }

        return users.stream()
                .map(user -> userResponseMapper.toResponse(user, organizationId))
                .toList();
    }

    @Override
    @Transactional
    public UserResponse update(UUID userId, UpdateUserRequest request) {
        User targetUser = findUser(userId);
        UUID managedOrgId = assertCanManageTargetUser(targetUser, true);

        if (StringUtils.hasText(request.getEmail())) {
            String normalizedEmail = request.getEmail().trim().toLowerCase(Locale.ROOT);
            if (!normalizedEmail.equalsIgnoreCase(targetUser.getEmail())
                    && userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
                throw new BadRequestException("Email is already registered: " + normalizedEmail);
            }
            targetUser.setEmail(normalizedEmail);
        }

        if (StringUtils.hasText(request.getName())) {
            targetUser.setName(request.getName().trim());
        }
        if (request.getMobileNumber() != null) {
            targetUser.setMobileNumber(trimToNull(request.getMobileNumber()));
        }

        UUID preferredOrgId = managedOrgId;
        if (Boolean.TRUE.equals(request.getClearOrganization())) {
            clearMemberships(targetUser.getId());
            preferredOrgId = null;
        } else if (request.getOrganizationIds() != null) {
            preferredOrgId = syncOrganizationMemberships(targetUser, request.getOrganizationIds());
        } else if (request.getOrganizationId() != null) {
            ensureMembershipAndSetDefault(targetUser, request.getOrganizationId());
            preferredOrgId = request.getOrganizationId();
        }

        User saved = userRepository.save(targetUser);

        if (request.getRoleIds() != null) {
            UUID roleOrgId = preferredOrgId != null
                    ? preferredOrgId
                    : rbacAccessGuard.resolveOrganizationIdForMemberTarget(null, targetUser.getId());
            memberRoleService.setMemberRoles(roleOrgId, targetUser.getId(), request.getRoleIds());
        }

        return userResponseMapper.toResponse(saved, preferredOrgId);
    }

    @Override
    @Transactional
    public UserResponse updateStatus(UUID userId, UserStatus status) {
        if (status == null) {
            throw new BadRequestException("User status must not be null");
        }
        User targetUser = findUser(userId);
        if (rbacAccessGuard.isSelf(userId) && status != UserStatus.ACTIVE) {
            throw new BadRequestException("You cannot deactivate or suspend your own account");
        }
        UUID managedOrgId = assertCanManageTargetUser(targetUser, false);

        targetUser.setStatus(status);
        User saved = userRepository.save(targetUser);

        if (status != UserStatus.ACTIVE) {
            tokenRevocationValidator.revokeAllUserTokens(userId, Instant.now());
        }

        return userResponseMapper.toResponse(saved, managedOrgId);
    }

    @Override
    @Transactional
    public void delete(UUID userId) {
        if (rbacAccessGuard.isSelf(userId)) {
            throw new BadRequestException("You cannot delete your own user account");
        }
        User targetUser = findUser(userId);
        assertCanManageTargetUser(targetUser, false);

        if (organizationRepository.countByOwnerId(userId) > 0) {
            throw new BadRequestException(
                    "User owns one or more organizations; transfer ownership or delete organizations first"
            );
        }

        tokenRevocationValidator.revokeAllUserTokens(userId, Instant.now());
        userRepository.delete(targetUser);
    }

    @Override
    @Transactional
    public void changePassword(UUID userId, String currentPassword, String newPassword) {
        User user = findUser(userId);
        if (!passwordEncoder.matches(currentPassword, user.getPasswordHash())) {
            throw new BadRequestException("Current password is incorrect");
        }

        user.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(user);
        tokenRevocationValidator.revokeAllUserTokens(userId, Instant.now());
    }

    @Override
    @Transactional
    public void resetPasswordByAdmin(UUID adminUserId, UUID targetUserId, String newPassword) {
        User targetUser = findUser(targetUserId);
        assertCanManageTargetUser(targetUser, false);

        targetUser.setPasswordHash(passwordEncoder.encode(newPassword));
        userRepository.save(targetUser);
        tokenRevocationValidator.revokeAllUserTokens(targetUserId, Instant.now());
    }

    private void switchDefaultOrganization(UUID userId, UUID targetOrgId) {
        Organization org = rbacAccessGuard.requireActiveOrganization(targetOrgId);
        OrganizationMember targetMembership = organizationMemberRepository
                .findByOrganizationIdAndUserIdAndStatus(org.getId(), userId, OrganizationMemberStatus.ACTIVE)
                .orElseThrow(() -> new AccessDeniedException(
                        "You are not an active member of organization " + targetOrgId
                ));

        List<OrganizationMember> memberships = organizationMemberRepository.findByUserId(userId);
        for (OrganizationMember member : memberships) {
            member.setDefaultOrganization(member.getId().equals(targetMembership.getId()));
        }
        organizationMemberRepository.saveAll(memberships);
    }

    private List<UUID> resolveCreateOrganizationIds(CreateUserRequest request) {
        Set<UUID> orgIds = new LinkedHashSet<>();
        if (request.getOrganizationIds() != null) {
            for (UUID id : request.getOrganizationIds()) {
                if (id != null) {
                    orgIds.add(id);
                }
            }
        }
        if (orgIds.isEmpty() && request.getOrganizationId() != null) {
            orgIds.add(request.getOrganizationId());
        }
        if (orgIds.isEmpty()) {
            SecurityUtils.getCurrentOrganizationId().ifPresent(orgIds::add);
        }
        return new ArrayList<>(orgIds);
    }

    private List<UUID> resolveRequestedRoleIds(List<UUID> roleIds, UUID singleRoleId) {
        Set<UUID> resolved = new LinkedHashSet<>();
        if (roleIds != null) {
            for (UUID id : roleIds) {
                if (id != null) {
                    resolved.add(id);
                }
            }
        }
        if (resolved.isEmpty() && singleRoleId != null) {
            resolved.add(singleRoleId);
        }
        return new ArrayList<>(resolved);
    }

    private List<Role> resolveRolesForCreate(List<UUID> requestedRoleIds) {
        if (!requestedRoleIds.isEmpty()) {
            List<Role> roles = new ArrayList<>();
            for (UUID roleId : requestedRoleIds) {
                Role role = roleRepository.findByIdWithOrganization(roleId)
                        .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleId));
                roles.add(role);
            }
            return roles;
        }
        return roleRepository.findByCodeAndOrganizationIsNull(DEFAULT_ROLE_CODE)
                .map(List::of)
                .orElseGet(List::of);
    }

    private void assignRolesOnNewMembership(
            OrganizationMember member,
            List<Role> roles,
            UUID organizationId,
            User actorRef
    ) {
        for (Role role : roles) {
            rbacAccessGuard.assertCanAssignOrRevokeRole(role, organizationId);
            MemberRole mr = new MemberRole();
            mr.setMember(member);
            mr.setRole(role);
            mr.setAssignedBy(actorRef);
            memberRoleRepository.save(mr);
        }
    }

    private UUID resolveVisibleOrganizationContext(UUID targetUserId) {
        if (rbacAccessGuard.isSuperAdmin() || rbacAccessGuard.isSelf(targetUserId)) {
            return SecurityUtils.getCurrentOrganizationId().orElse(null);
        }
        UUID callerOrgId = rbacAccessGuard.resolveTargetOrganizationId(null);
        rbacAccessGuard.assertCanReadOrganization(callerOrgId);
        boolean targetIsMember = organizationMemberRepository.existsByOrganizationIdAndUserId(callerOrgId, targetUserId);
        if (!targetIsMember) {
            throw new AccessDeniedException(
                    "Access denied: user " + targetUserId + " does not belong to your organization"
            );
        }
        return callerOrgId;
    }

    private UUID assertCanManageTargetUser(User targetUser, boolean allowSelf) {
        if (rbacAccessGuard.isSuperAdmin()) {
            return SecurityUtils.getCurrentOrganizationId().orElse(null);
        }
        if (allowSelf && rbacAccessGuard.isSelf(targetUser.getId())) {
            return SecurityUtils.getCurrentOrganizationId().orElse(null);
        }

        UUID callerOrgId = rbacAccessGuard.resolveTargetOrganizationId(null);
        rbacAccessGuard.assertCanManageOrganization(callerOrgId);

        if (!organizationMemberRepository.existsByOrganizationIdAndUserId(callerOrgId, targetUser.getId())) {
            throw new AccessDeniedException(
                    "Access denied: user " + targetUser.getId() + " is not a member of your organization"
            );
        }

        boolean targetIsSuperAdmin = organizationMemberRepository.findByUserId(targetUser.getId()).stream()
                .flatMap(m -> memberRoleRepository.findByMemberIdWithRole(m.getId()).stream())
                .anyMatch(mr -> mr.getRole() != null && SUPER_ADMIN_CODE.equalsIgnoreCase(mr.getRole().getCode()));
        if (targetIsSuperAdmin) {
            throw new AccessDeniedException("Only a Super Administrator can manage a Super Administrator account");
        }

        return callerOrgId;
    }

    private void clearMemberships(UUID userId) {
        if (!rbacAccessGuard.isSuperAdmin()) {
            throw new AccessDeniedException("Only a Super Administrator can clear all user organization memberships");
        }
        if (organizationRepository.countByOwnerId(userId) > 0) {
            throw new BadRequestException("Cannot clear organization memberships while user owns an organization");
        }
        List<OrganizationMember> memberships = organizationMemberRepository.findByUserId(userId);
        organizationMemberRepository.deleteAll(memberships);
    }

    private UUID syncOrganizationMemberships(User targetUser, List<UUID> requestedOrgIds) {
        Set<UUID> targetOrgIds = new LinkedHashSet<>();
        for (UUID orgId : requestedOrgIds) {
            if (orgId != null) {
                rbacAccessGuard.assertCanManageOrganization(orgId);
                rbacAccessGuard.requireActiveOrganization(orgId);
                targetOrgIds.add(orgId);
            }
        }

        List<OrganizationMember> existing = organizationMemberRepository.findByUserId(targetUser.getId());
        for (OrganizationMember member : existing) {
            UUID orgId = member.getOrganization().getId();
            boolean isOwner = member.getOrganization().getOwner() != null
                    && member.getOrganization().getOwner().getId().equals(targetUser.getId());
            if (!targetOrgIds.contains(orgId) && !isOwner) {
                rbacAccessGuard.assertCanManageOrganization(orgId);
                organizationMemberRepository.delete(member);
            }
        }

        User actorRef = resolveActorReference();
        UUID firstOrgId = null;
        for (UUID orgId : targetOrgIds) {
            if (firstOrgId == null) {
                firstOrgId = orgId;
            }
            if (organizationMemberRepository.findByOrganizationIdAndUserId(orgId, targetUser.getId()).isEmpty()) {
                Organization org = rbacAccessGuard.requireActiveOrganization(orgId);
                OrganizationMember member = new OrganizationMember();
                member.setOrganization(org);
                member.setUser(targetUser);
                member.setStatus(OrganizationMemberStatus.ACTIVE);
                member.setInvitedBy(actorRef);
                member.setJoinedAt(Instant.now());
                member.setDefaultOrganization(orgId.equals(firstOrgId));
                organizationMemberRepository.save(member);
            }
        }
        return firstOrgId;
    }

    private void ensureMembershipAndSetDefault(User targetUser, UUID targetOrgId) {
        if (!rbacAccessGuard.isSelf(targetUser.getId())) {
            rbacAccessGuard.assertCanManageOrganization(targetOrgId);
        }
        Organization org = rbacAccessGuard.requireActiveOrganization(targetOrgId);

        OrganizationMember targetMembership = organizationMemberRepository
                .findByOrganizationIdAndUserId(org.getId(), targetUser.getId())
                .map(existing -> {
                    if (rbacAccessGuard.isSelf(targetUser.getId())
                            && !rbacAccessGuard.isSuperAdmin()
                            && existing.getStatus() != OrganizationMemberStatus.ACTIVE) {
                        throw new AccessDeniedException(
                                "Active membership in organization " + targetOrgId + " is required"
                        );
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    if (rbacAccessGuard.isSelf(targetUser.getId()) && !rbacAccessGuard.isSuperAdmin()) {
                        throw new AccessDeniedException(
                                "You cannot add yourself to an organization without administrative approval"
                        );
                    }
                    OrganizationMember created = new OrganizationMember();
                    created.setOrganization(org);
                    created.setUser(targetUser);
                    created.setStatus(OrganizationMemberStatus.ACTIVE);
                    created.setInvitedBy(resolveActorReference());
                    created.setJoinedAt(Instant.now());
                    return organizationMemberRepository.save(created);
                });

        List<OrganizationMember> memberships = organizationMemberRepository.findByUserId(targetUser.getId());
        for (OrganizationMember member : memberships) {
            member.setDefaultOrganization(member.getId().equals(targetMembership.getId()));
        }
        organizationMemberRepository.saveAll(memberships);
    }

    private List<UserResponse> filterAndMapUsers(
            List<User> users,
            UserStatus status,
            String search,
            UUID preferredOrgId
    ) {
        String lowerSearch = search != null ? search.toLowerCase(Locale.ROOT) : null;
        return users.stream()
                .filter(u -> status == null || u.getStatus() == status)
                .filter(u -> lowerSearch == null
                        || (u.getName() != null && u.getName().toLowerCase(Locale.ROOT).contains(lowerSearch))
                        || (u.getEmail() != null && u.getEmail().toLowerCase(Locale.ROOT).contains(lowerSearch)))
                .map(u -> userResponseMapper.toResponse(u, preferredOrgId))
                .toList();
    }

    private User findUser(UUID userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    private User resolveActorReference() {
        UUID actorId = rbacAccessGuard.requireCurrentUserId();
        return userRepository.existsById(actorId) ? userRepository.getReferenceById(actorId) : null;
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
