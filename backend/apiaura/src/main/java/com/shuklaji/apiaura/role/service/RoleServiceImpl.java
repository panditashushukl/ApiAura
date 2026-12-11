package com.shuklaji.apiaura.role.service;

import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.ResourceNotFoundException;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.role.dto.request.CreateRoleRequest;
import com.shuklaji.apiaura.role.dto.request.UpdateRoleRequest;
import com.shuklaji.apiaura.role.dto.response.RoleResponse;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RoleServiceImpl implements RoleService {

    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    private final RoleRepository roleRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final RbacAccessGuard rbacAccessGuard;
    private final RolePermissionServiceImpl rolePermissionService;

    @Override
    @Transactional
    public RoleResponse create(CreateRoleRequest request) {
        String normalizedCode = request.getCode().trim().toUpperCase(Locale.ROOT);

        Role role = new Role();
        role.setName(request.getName().trim());
        role.setCode(normalizedCode);
        role.setDescription(trimToNull(request.getDescription()));
        role.setSystemRole(request.isSystemRole());

        if (request.isSystemRole()) {
            if (!rbacAccessGuard.isSuperAdmin()) {
                throw new AccessDeniedException("Only a Super Administrator can create system roles");
            }
            if (request.getOrganizationId() != null) {
                throw new BadRequestException("System roles cannot be scoped to an organization");
            }
            if (roleRepository.existsByCodeAndOrganizationIsNull(normalizedCode)) {
                throw new BadRequestException("System role code already exists: " + normalizedCode);
            }
        } else {
            UUID orgId = rbacAccessGuard.resolveTargetOrganizationId(request.getOrganizationId());
            rbacAccessGuard.assertCanManageOrganization(orgId);
            Organization organization = rbacAccessGuard.requireActiveOrganization(orgId);

            if (roleRepository.existsByCodeAndOrganizationId(normalizedCode, orgId)) {
                throw new BadRequestException("Role code already exists in this organization: " + normalizedCode);
            }
            role.setOrganization(organization);
        }

        Role savedRole = roleRepository.save(role);

        if (request.getPermissionIds() != null && !request.getPermissionIds().isEmpty()) {
            List<PermissionResponse> granted =
                    rolePermissionService.replaceRolePermissionsInternal(savedRole, request.getPermissionIds());
            return RoleResponse.builder()
                    .id(savedRole.getId())
                    .name(savedRole.getName())
                    .code(savedRole.getCode())
                    .description(savedRole.getDescription())
                    .systemRole(savedRole.isSystemRole())
                    .organizationId(savedRole.getOrganization() != null ? savedRole.getOrganization().getId() : null)
                    .organizationName(savedRole.getOrganization() != null ? savedRole.getOrganization().getName() : null)
                    .createdAt(savedRole.getCreatedAt())
                    .updatedAt(savedRole.getUpdatedAt())
                    .permissions(granted)
                    .build();
        }

        return RoleResponse.from(savedRole);
    }

    @Override
    public RoleResponse getById(UUID roleId, boolean includePermissions) {
        Role role = includePermissions
                ? roleRepository.findByIdWithPermissions(roleId)
                        .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleId))
                : roleRepository.findByIdWithOrganization(roleId)
                        .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleId));

        rbacAccessGuard.assertCanReadRole(role);
        return includePermissions
                ? RoleResponse.fromWithPermissions(role)
                : RoleResponse.from(role);
    }

    @Override
    public List<RoleResponse> getAll(UUID organizationId, String scope) {
        String normalizedScope = StringUtils.hasText(scope)
                ? scope.trim().toLowerCase(Locale.ROOT)
                : "all";

        List<Role> roles;
        if ("system".equals(normalizedScope)) {
            roles = roleRepository.findBySystemRoleTrueWithOrganization();
        } else if (rbacAccessGuard.isSuperAdmin()) {
            if (organizationId != null) {
                roles = "org".equals(normalizedScope)
                        ? roleRepository.findByOrganizationIdWithOrganization(organizationId)
                        : roleRepository.findByOrganizationIdOrSystemRoleTrueWithOrganization(organizationId);
            } else {
                roles = roleRepository.findAllWithOrganization();
            }
        } else {
            UUID targetOrgId = rbacAccessGuard.resolveTargetOrganizationId(organizationId);
            rbacAccessGuard.assertCanReadOrganization(targetOrgId);
            roles = "org".equals(normalizedScope)
                    ? roleRepository.findByOrganizationIdWithOrganization(targetOrgId)
                    : roleRepository.findByOrganizationIdOrSystemRoleTrueWithOrganization(targetOrgId);
        }

        return roles.stream()
                .map(RoleResponse::from)
                .toList();
    }

    @Override
    @Transactional
    public RoleResponse update(UUID roleId, UpdateRoleRequest request) {
        Role role = roleRepository.findByIdWithOrganization(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleId));

        rbacAccessGuard.assertCanManageRole(role);

        if (SUPER_ADMIN_CODE.equalsIgnoreCase(role.getCode()) && role.isSystemRole()) {
            throw new BadRequestException("The SUPER_ADMIN system role cannot be modified");
        }

        if (StringUtils.hasText(request.getName())) {
            role.setName(request.getName().trim());
        }
        if (request.getDescription() != null) {
            role.setDescription(trimToNull(request.getDescription()));
        }

        return RoleResponse.from(roleRepository.save(role));
    }

    @Override
    @Transactional
    public void delete(UUID roleId) {
        Role role = roleRepository.findByIdWithOrganization(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleId));

        rbacAccessGuard.assertCanManageRole(role);

        if (role.isSystemRole() || SUPER_ADMIN_CODE.equalsIgnoreCase(role.getCode())) {
            throw new BadRequestException("System roles cannot be deleted");
        }

        if (memberRoleRepository.countByRoleId(roleId) > 0) {
            throw new BadRequestException(
                    "Role cannot be deleted while it is assigned to one or more organization members"
            );
        }

        roleRepository.delete(role);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
