package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Loads user credentials and multi-tenant organization-scoped RBAC authorities.
 */
@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {

    private static final String SUPER_ADMIN_ROLE = "SUPER_ADMIN";
    private static final String DEFAULT_ROLE_AUTHORITY = "ROLE_USER";

    private final UserRepository userRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final PermissionRepository permissionRepository;

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) throws UsernameNotFoundException {
        if (!StringUtils.hasText(email)) {
            throw new UsernameNotFoundException("Invalid email or password");
        }
        User user = userRepository.findByEmailIgnoreCase(email.trim())
                .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password"));

        return buildPrincipal(user, null, null, true);
    }

    /**
     * Loads and validates an authenticated {@link UserPrincipal} for JWT requests,
     * resolving active organization context and tenant-scoped roles and permissions.
     */
    @Transactional(readOnly = true)
    public UserPrincipal loadUserPrincipalForJwt(
            UUID userId,
            UUID headerOrganizationId,
            UUID tokenOrganizationId
    ) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new JwtValidationException(JwtAuthenticationErrorCode.USER_NOT_FOUND));

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new JwtValidationException(
                    JwtAuthenticationErrorCode.USER_INACTIVE,
                    "User account is " + user.getStatus().name().toLowerCase(Locale.ROOT)
            );
        }

        return buildPrincipal(user, headerOrganizationId, tokenOrganizationId, false);
    }

    private UserPrincipal buildPrincipal(
            User user,
            UUID headerOrganizationId,
            UUID tokenOrganizationId,
            boolean includePassword
    ) {
        Optional<OrganizationMember> activeMembership = resolveActiveMembership(
                user.getId(),
                headerOrganizationId,
                tokenOrganizationId
        );

        UUID activeOrganizationId = activeMembership
                .map(member -> member.getOrganization().getId())
                .orElse(null);

        Set<String> roleCodes = new LinkedHashSet<>();
        Set<String> permissionCodes = new LinkedHashSet<>();
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();

        if (activeOrganizationId != null) {
            populateOrganizationAuthorities(
                    user.getId(),
                    activeOrganizationId,
                    roleCodes,
                    permissionCodes,
                    authorities
            );
        }

        if (authorities.isEmpty()) {
            authorities.add(new SimpleGrantedAuthority(DEFAULT_ROLE_AUTHORITY));
        }

        return new UserPrincipal(
                user.getId(),
                user.getEmail(),
                user.getName(),
                includePassword ? user.getPasswordHash() : null,
                user.getStatus(),
                activeOrganizationId,
                roleCodes,
                permissionCodes,
                authorities
        );
    }

    private Optional<OrganizationMember> resolveActiveMembership(
            UUID userId,
            UUID headerOrganizationId,
            UUID tokenOrganizationId
    ) {
        if (headerOrganizationId != null) {
            Optional<OrganizationMember> requested = findActiveMembershipInActiveOrg(headerOrganizationId, userId);
            if (requested.isEmpty()) {
                throw new OrganizationAccessDeniedException(
                        "Access denied: active membership in the requested organization is required"
                );
            }
            return requested;
        }

        if (tokenOrganizationId != null) {
            return findActiveMembershipInActiveOrg(tokenOrganizationId, userId);
        }

        Optional<OrganizationMember> defaultMembership = organizationMemberRepository
                .findByUserIdAndDefaultOrganizationTrue(userId)
                .filter(this::isActiveMemberAndOrganization);

        if (defaultMembership.isPresent()) {
            return defaultMembership;
        }

        return organizationMemberRepository
                .findByUserIdAndStatus(userId, OrganizationMemberStatus.ACTIVE)
                .stream()
                .filter(this::isActiveMemberAndOrganization)
                .findFirst();
    }

    private Optional<OrganizationMember> findActiveMembershipInActiveOrg(UUID organizationId, UUID userId) {
        return organizationMemberRepository
                .findByOrganizationIdAndUserIdAndStatus(organizationId, userId, OrganizationMemberStatus.ACTIVE)
                .filter(this::isActiveMemberAndOrganization);
    }

    private boolean isActiveMemberAndOrganization(OrganizationMember member) {
        return member.getStatus() == OrganizationMemberStatus.ACTIVE
                && member.getOrganization() != null
                && member.getOrganization().getStatus() == OrganizationStatus.ACTIVE;
    }

    private void populateOrganizationAuthorities(
            UUID userId,
            UUID organizationId,
            Set<String> roleCodes,
            Set<String> permissionCodes,
            Set<GrantedAuthority> authorities
    ) {
        List<MemberRole> memberRoles = memberRoleRepository.findByUserIdAndOrganizationIdWithRole(
                userId,
                organizationId
        );

        boolean isSuperAdmin = false;
        for (MemberRole memberRole : memberRoles) {
            if (memberRole.getRole() == null || !StringUtils.hasText(memberRole.getRole().getCode())) {
                continue;
            }
            String roleCode = memberRole.getRole().getCode().trim().toUpperCase(Locale.ROOT);
            roleCodes.add(roleCode);
            authorities.add(new SimpleGrantedAuthority("ROLE_" + roleCode));
            authorities.add(new SimpleGrantedAuthority(roleCode));

            if (SUPER_ADMIN_ROLE.equals(roleCode)) {
                isSuperAdmin = true;
                authorities.add(new SimpleGrantedAuthority("*"));
            }
        }

        List<Permission> permissions = isSuperAdmin
                ? permissionRepository.findAll()
                : permissionRepository.findAllByUserIdAndOrganizationIdAndMemberStatus(
                        userId,
                        organizationId,
                        OrganizationMemberStatus.ACTIVE
                );

        for (Permission permission : permissions) {
            if (permission != null && StringUtils.hasText(permission.getCode())) {
                String permissionCode = permission.getCode().trim();
                permissionCodes.add(permissionCode);
                authorities.add(new SimpleGrantedAuthority(permissionCode));
            }
        }
    }
}
