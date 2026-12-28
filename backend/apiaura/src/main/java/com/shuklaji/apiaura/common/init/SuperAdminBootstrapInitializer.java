package com.shuklaji.apiaura.common.init;

import com.shuklaji.apiaura.common.config.AdminProperties;
import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.organization.entity.Organization;
import com.shuklaji.apiaura.organization.entity.OrganizationMember;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.permission.entity.Permission;
import com.shuklaji.apiaura.permission.entity.RolePermission;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.permission.repository.RolePermissionRepository;
import com.shuklaji.apiaura.role.entity.MemberRole;
import com.shuklaji.apiaura.role.entity.Role;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.List;
import java.util.Locale;

/**
 * Automatically and idempotently seeds default RBAC permissions, system roles
 * ({@code SUPER_ADMIN}, {@code ADMIN}, {@code GUEST}), the default platform organization,
 * and the configured Super Administrator account on application startup.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "security.admin.auto-seed", havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class SuperAdminBootstrapInitializer implements ApplicationRunner {

    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";
    private static final String ADMIN_CODE = "ADMIN";
    private static final String GUEST_CODE = "GUEST";

    private final AdminProperties adminProperties;
    private final PermissionRepository permissionRepository;
    private final RoleRepository roleRepository;
    private final RolePermissionRepository rolePermissionRepository;
    private final UserRepository userRepository;
    private final OrganizationRepository organizationRepository;
    private final OrganizationMemberRepository organizationMemberRepository;
    private final MemberRoleRepository memberRoleRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        seed();
    }

    @Transactional
    public void seed() {
        List<Permission> allPermissions = seedDefaultPermissions();

        Role superAdminRole = findOrCreateSystemRole(
                SUPER_ADMIN_CODE,
                "Super Admin",
                "Super Administrator with platform-wide access"
        );
        Role adminRole = findOrCreateSystemRole(
                ADMIN_CODE,
                StringUtils.hasText(adminProperties.getRoleName())
                        ? adminProperties.getRoleName().trim()
                        : "Administrator",
                "Organization Administrator role"
        );
        Role guestRole = findOrCreateSystemRole(
                GUEST_CODE,
                "Guest",
                "Default baseline role for newly joined organization members"
        );

        grantMissingPermissions(superAdminRole, allPermissions);
        grantMissingPermissions(adminRole, allPermissions);
        grantPermissionsByCode(guestRole, List.of("project:read", "collection:read", "api:read"));

        if (!StringUtils.hasText(adminProperties.getEmail()) || !StringUtils.hasText(adminProperties.getPassword())) {
            log.warn("Super Admin auto-seeding skipped user creation: security.admin.email or password is blank");
            return;
        }

        String normalizedEmail = adminProperties.getEmail().trim().toLowerCase(Locale.ROOT);
        String displayName = StringUtils.hasText(adminProperties.getName())
                ? adminProperties.getName().trim()
                : "System Admin";

        User superAdmin = userRepository.findByEmailIgnoreCase(normalizedEmail)
                .map(existing -> {
                    if (existing.getStatus() != UserStatus.ACTIVE) {
                        existing.setStatus(UserStatus.ACTIVE);
                        return userRepository.save(existing);
                    }
                    return existing;
                })
                .orElseGet(() -> {
                    User created = new User();
                    created.setName(displayName);
                    created.setEmail(normalizedEmail);
                    created.setPasswordHash(passwordEncoder.encode(adminProperties.getPassword()));
                    created.setStatus(UserStatus.ACTIVE);
                    return userRepository.save(created);
                });

        OrganizationMember membership = ensurePlatformMembership(superAdmin);

        if (!memberRoleRepository.existsByMemberIdAndRoleId(membership.getId(), superAdminRole.getId())) {
            MemberRole memberRole = new MemberRole();
            memberRole.setMember(membership);
            memberRole.setRole(superAdminRole);
            memberRole.setAssignedBy(superAdmin);
            memberRoleRepository.save(memberRole);
            log.info("Assigned SUPER_ADMIN role to bootstrap user {}", normalizedEmail);
        }

        log.info("SuperAdminBootstrapInitializer verified Super Admin account: {}", normalizedEmail);
    }

    private List<Permission> seedDefaultPermissions() {
        List<PermissionDefinition> definitions = List.of(
                // Organizations
                def("Create Organization", "organization:create", "organization", "create", "Allows creating organizations"),
                def("Read Organization", "organization:read", "organization", "read", "Allows viewing organization details"),
                def("Update Organization", "organization:update", "organization", "update", "Allows modifying organization settings"),
                def("Delete Organization", "organization:delete", "organization", "delete", "Allows deleting organizations"),

                // Organization Members
                def("Add Organization Member", "organization_member:create", "organization_member", "create", "Allows adding members to an organization"),
                def("Read Organization Member", "organization_member:read", "organization_member", "read", "Allows viewing organization members"),
                def("Update Organization Member", "organization_member:update", "organization_member", "update", "Allows updating organization member status"),
                def("Remove Organization Member", "organization_member:delete", "organization_member", "delete", "Allows removing organization members"),

                // Users
                def("Create User", "user:create", "user", "create", "Allows creating and inviting users"),
                def("Read User", "user:read", "user", "read", "Allows viewing users and roles"),
                def("Update User", "user:update", "user", "update", "Allows updating user details and status"),
                def("Delete User", "user:delete", "user", "delete", "Allows deleting user accounts"),

                // Roles
                def("Create Role", "role:create", "role", "create", "Allows creating custom RBAC roles"),
                def("Read Role", "role:read", "role", "read", "Allows viewing roles and assigned permissions"),
                def("Update Role", "role:update", "role", "update", "Allows updating role definitions and permissions"),
                def("Delete Role", "role:delete", "role", "delete", "Allows deleting custom roles"),
                def("Assign Role", "role:assign", "role", "assign", "Allows assigning and revoking member roles"),

                // Permissions
                def("Create Permission", "permission:create", "permission", "create", "Allows creating global permissions"),
                def("Read Permission", "permission:read", "permission", "read", "Allows viewing permissions"),
                def("Update Permission", "permission:update", "permission", "update", "Allows updating permission metadata"),
                def("Delete Permission", "permission:delete", "permission", "delete", "Allows deleting unassigned permissions"),

                // Projects
                def("Create Project", "project:create", "project", "create", "Allows creating projects"),
                def("Read Project", "project:read", "project", "read", "Allows viewing project details"),
                def("Update Project", "project:update", "project", "update", "Allows modifying project settings"),
                def("Delete Project", "project:delete", "project", "delete", "Allows deleting projects"),
                def("Import Project Collection", "project:import", "project", "import", "Allows importing Postman or OpenAPI definitions into a project"),
                def("Export Project Collection", "project:export", "project", "export", "Allows exporting project collections"),

                // Project Members
                def("Add Project Member", "project_member:create", "project_member", "create", "Allows adding members to a project"),
                def("Read Project Member", "project_member:read", "project_member", "read", "Allows viewing project members"),
                def("Update Project Member", "project_member:update", "project_member", "update", "Allows modifying project member roles"),
                def("Remove Project Member", "project_member:delete", "project_member", "delete", "Allows removing members from a project"),

                // Collections & Folders
                def("Create Collection", "collection:create", "collection", "create", "Allows creating collections and folders"),
                def("Read Collection", "collection:read", "collection", "read", "Allows viewing collections and folders"),
                def("Update Collection", "collection:update", "collection", "update", "Allows modifying collections and folders"),
                def("Delete Collection", "collection:delete", "collection", "delete", "Allows deleting collections and folders"),

                // Environments
                def("Create Environment", "environment:create", "environment", "create", "Allows creating environments and variables"),
                def("Read Environment", "environment:read", "environment", "read", "Allows viewing environments and variables"),
                def("Update Environment", "environment:update", "environment", "update", "Allows modifying environments and variables"),
                def("Delete Environment", "environment:delete", "environment", "delete", "Allows deleting environments and variables"),

                // APIs
                def("Create API", "api:create", "api", "create", "Allows creating APIs and requests"),
                def("Read API", "api:read", "api", "read", "Allows viewing APIs and requests"),
                def("Update API", "api:update", "api", "update", "Allows modifying APIs and requests"),
                def("Delete API", "api:delete", "api", "delete", "Allows deleting APIs and requests"),
                def("Execute API", "api:execute", "api", "execute", "Allows executing HTTP requests and saved APIs"),

                // Scripts
                def("Create Script", "script:create", "script", "create", "Allows creating pre-request and post-response scripts"),
                def("Read Script", "script:read", "script", "read", "Allows viewing scripts"),
                def("Update Script", "script:update", "script", "update", "Allows modifying scripts"),
                def("Delete Script", "script:delete", "script", "delete", "Allows deleting scripts"),

                // Test Cases
                def("Create Test Case", "test_case:create", "test_case", "create", "Allows creating test cases and assertions"),
                def("Read Test Case", "test_case:read", "test_case", "read", "Allows viewing test cases and execution results"),
                def("Update Test Case", "test_case:update", "test_case", "update", "Allows modifying test cases and assertions"),
                def("Delete Test Case", "test_case:delete", "test_case", "delete", "Allows deleting test cases and assertions"),
                def("Execute Test Case", "test_case:execute", "test_case", "execute", "Allows running automated test suites"),

                // Workflows
                def("Create Workflow", "workflow:create", "workflow", "create", "Allows creating automated workflows"),
                def("Read Workflow", "workflow:read", "workflow", "read", "Allows viewing workflows and steps"),
                def("Update Workflow", "workflow:update", "workflow", "update", "Allows modifying workflow definitions and steps"),
                def("Delete Workflow", "workflow:delete", "workflow", "delete", "Allows deleting workflows"),
                def("Execute Workflow", "workflow:execute", "workflow", "execute", "Allows executing multi-step API workflows"),

                // Workflow Monitors
                def("Create Monitor", "monitor:create", "monitor", "create", "Allows creating scheduled workflow monitors"),
                def("Read Monitor", "monitor:read", "monitor", "read", "Allows viewing scheduled workflow monitors"),
                def("Update Monitor", "monitor:update", "monitor", "update", "Allows enabling, disabling, or updating monitors"),
                def("Delete Monitor", "monitor:delete", "monitor", "delete", "Allows deleting scheduled workflow monitors"),

                // Execution Logs
                def("Read Execution Log", "execution_log:read", "execution_log", "read", "Allows viewing HTTP execution history logs"),
                def("Delete Execution Log", "execution_log:delete", "execution_log", "delete", "Allows clearing project execution history logs"),

                // Audit Logs
                def("Read Audit Log", "audit_log:read", "audit_log", "read", "Allows viewing project activity and change audit logs"),
                def("Export Audit Log", "audit_log:export", "audit_log", "export", "Allows exporting audit logs as CSV"),

                // AI Copilot
                def("Create AI Session", "ai:create", "ai", "create", "Allows creating AI sessions and sending prompts"),
                def("Read AI Session", "ai:read", "ai", "read", "Allows viewing AI sessions and proposed actions"),
                def("Delete AI Session", "ai:delete", "ai", "delete", "Allows archiving AI sessions"),
                def("Execute AI Action", "ai:execute", "ai", "execute", "Allows confirming or rejecting pending AI tool actions")
        );

        return definitions.stream()
                .map(def -> permissionRepository.findByCode(def.code())
                        .orElseGet(() -> {
                            Permission permission = new Permission();
                            permission.setName(def.name());
                            permission.setCode(def.code());
                            permission.setResource(def.resource());
                            permission.setAction(def.action());
                            permission.setDescription(def.description());
                            return permissionRepository.save(permission);
                        }))
                .toList();
    }

    private Role findOrCreateSystemRole(String code, String name, String description) {
        return roleRepository.findByCodeAndOrganizationIsNull(code)
                .orElseGet(() -> {
                    Role role = new Role();
                    role.setName(name);
                    role.setCode(code);
                    role.setDescription(description);
                    role.setSystemRole(true);
                    role.setOrganization(null);
                    return roleRepository.save(role);
                });
    }

    private void grantMissingPermissions(Role role, List<Permission> permissions) {
        for (Permission permission : permissions) {
            if (!rolePermissionRepository.existsByRoleIdAndPermissionId(role.getId(), permission.getId())) {
                RolePermission rp = new RolePermission();
                rp.setRole(role);
                rp.setPermission(permission);
                rolePermissionRepository.save(rp);
            }
        }
    }

    private void grantPermissionsByCode(Role role, List<String> codes) {
        List<Permission> matched = permissionRepository.findByCodeIn(codes);
        grantMissingPermissions(role, matched);
    }

    private OrganizationMember ensurePlatformMembership(User superAdmin) {
        List<OrganizationMember> existingMemberships = organizationMemberRepository.findByUserId(superAdmin.getId());
        if (!existingMemberships.isEmpty()) {
            OrganizationMember chosen = existingMemberships.stream()
                    .filter(OrganizationMember::isDefaultOrganization)
                    .findFirst()
                    .orElse(existingMemberships.get(0));
            if (chosen.getStatus() != OrganizationMemberStatus.ACTIVE) {
                chosen.setStatus(OrganizationMemberStatus.ACTIVE);
                chosen = organizationMemberRepository.save(chosen);
            }
            return chosen;
        }

        String orgName = StringUtils.hasText(adminProperties.getOrganizationName())
                ? adminProperties.getOrganizationName().trim()
                : "ApiAura";
        String orgSlug = StringUtils.hasText(adminProperties.getOrganizationSlug())
                ? adminProperties.getOrganizationSlug().trim().toLowerCase(Locale.ROOT)
                : "apiaura";

        Organization platformOrg = organizationRepository.findBySlugIgnoreCase(orgSlug)
                .orElseGet(() -> {
                    Organization created = new Organization();
                    created.setName(orgName);
                    created.setSlug(orgSlug);
                    created.setDescription("Default platform organization");
                    created.setOwner(superAdmin);
                    created.setStatus(OrganizationStatus.ACTIVE);
                    return organizationRepository.save(created);
                });

        return organizationMemberRepository
                .findByOrganizationIdAndUserId(platformOrg.getId(), superAdmin.getId())
                .orElseGet(() -> {
                    OrganizationMember member = new OrganizationMember();
                    member.setOrganization(platformOrg);
                    member.setUser(superAdmin);
                    member.setStatus(OrganizationMemberStatus.ACTIVE);
                    member.setDefaultOrganization(true);
                    member.setInvitedBy(superAdmin);
                    member.setJoinedAt(Instant.now());
                    return organizationMemberRepository.save(member);
                });
    }

    private static PermissionDefinition def(
            String name,
            String code,
            String resource,
            String action,
            String description
    ) {
        return new PermissionDefinition(name, code, resource, action, description);
    }

    private record PermissionDefinition(
            String name,
            String code,
            String resource,
            String action,
            String description
    ) {
    }
}
