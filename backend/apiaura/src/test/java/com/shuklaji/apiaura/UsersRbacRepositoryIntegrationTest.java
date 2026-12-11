package com.shuklaji.apiaura;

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
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class UsersRbacRepositoryIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationMemberRepository organizationMemberRepository;

    @Autowired
    private RoleRepository roleRepository;

    @Autowired
    private PermissionRepository permissionRepository;

    @Autowired
    private MemberRoleRepository memberRoleRepository;

    @Autowired
    private RolePermissionRepository rolePermissionRepository;

    @Autowired
    private EntityManager entityManager;

    @BeforeEach
    void isolateTestTransactionState() {
        // Isolate each rolled-back @Transactional test even when local Postgres already contains bootstrapped data.
        memberRoleRepository.deleteAllInBatch();
        rolePermissionRepository.deleteAllInBatch();
        organizationMemberRepository.deleteAllInBatch();
        organizationRepository.deleteAllInBatch();
        roleRepository.deleteAllInBatch();
        permissionRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();
        entityManager.flush();
        entityManager.clear();
    }

    @Test
    void shouldPersistAndQueryFullMultiTenantRbacGraph() {
        User owner = createUser("Owner User", "owner@apiaura.test", UserStatus.ACTIVE);
        User memberUser = createUser("Member User", "member@apiaura.test", UserStatus.ACTIVE);

        Organization orgAlpha = createOrganization("Org Alpha", "org-alpha", owner);
        orgAlpha.setLegalName("Alpha Systems Pvt. Ltd.");
        orgAlpha.setDescription("API engineering and automation company");
        orgAlpha.setEmail("hello@alpha.test");
        orgAlpha.setPhone("+91 9876543210");
        orgAlpha.setWebsiteUrl("https://alpha.test");
        orgAlpha.setLogoUrl("https://alpha.test/logo.png");
        orgAlpha.setIndustry("Software");
        orgAlpha.setCompanySize("51-200");
        orgAlpha.setTaxId("27AABCU9603R1ZM");
        orgAlpha.setRegistrationNumber("U72900MH2026PTC000001");
        orgAlpha.setAddressLine1("101 Tech Park");
        orgAlpha.setAddressLine2("Floor 4");
        orgAlpha.setCity("Bengaluru");
        orgAlpha.setState("Karnataka");
        orgAlpha.setPostalCode("560001");
        orgAlpha.setCountry("India");
        orgAlpha.setTimezone("Asia/Kolkata");
        organizationRepository.save(orgAlpha);

        Organization orgBeta = createOrganization("Org Beta", "org-beta", owner);

        OrganizationMember alphaMembership = createMembership(orgAlpha, memberUser, owner, OrganizationMemberStatus.ACTIVE, true);
        OrganizationMember betaMembership = createMembership(orgBeta, memberUser, owner, OrganizationMemberStatus.PENDING, false);

        Permission readApi = createPermission("Read APIs", "api:read", "api", "read");
        Permission writeApi = createPermission("Create APIs", "api:create", "api", "create");

        Role systemAdminRole = createRole("System Admin", "ADMIN", true, null);
        Role alphaDevRole = createRole("Alpha Developer", "DEVELOPER", false, orgAlpha);
        Role betaDevRole = createRole("Beta Developer", "DEVELOPER", false, orgBeta);

        assignPermission(systemAdminRole, readApi);
        assignPermission(systemAdminRole, writeApi);
        assignPermission(alphaDevRole, readApi);
        assignPermission(alphaDevRole, writeApi);
        assignPermission(betaDevRole, readApi);

        assignRole(alphaMembership, alphaDevRole, owner);
        assignRole(betaMembership, betaDevRole, owner);

        entityManager.flush();
        entityManager.clear();

        // User queries
        assertThat(userRepository.findByEmailIgnoreCase("OWNER@APIAURA.TEST")).isPresent();
        assertThat(userRepository.existsByEmailIgnoreCase("member@apiaura.test")).isTrue();
        assertThat(userRepository.findAllByOrganizationId(orgAlpha.getId()))
                .extracting(User::getEmail)
                .containsExactly("member@apiaura.test");
        assertThat(userRepository.countByStatus(UserStatus.ACTIVE)).isEqualTo(2);

        // Organization queries
        assertThat(organizationRepository.findBySlugIgnoreCase("ORG-ALPHA"))
                .get()
                .satisfies(org -> {
                    assertThat(org.getLegalName()).isEqualTo("Alpha Systems Pvt. Ltd.");
                    assertThat(org.getEmail()).isEqualTo("hello@alpha.test");
                    assertThat(org.getPhone()).isEqualTo("+91 9876543210");
                    assertThat(org.getWebsiteUrl()).isEqualTo("https://alpha.test");
                    assertThat(org.getIndustry()).isEqualTo("Software");
                    assertThat(org.getCompanySize()).isEqualTo("51-200");
                    assertThat(org.getTaxId()).isEqualTo("27AABCU9603R1ZM");
                    assertThat(org.getCity()).isEqualTo("Bengaluru");
                    assertThat(org.getCountry()).isEqualTo("India");
                    assertThat(org.getTimezone()).isEqualTo("Asia/Kolkata");
                });
        assertThat(organizationRepository.existsByEmailIgnoreCase("HELLO@ALPHA.TEST")).isTrue();
        assertThat(organizationRepository.findByEmailIgnoreCase("HELLO@ALPHA.TEST")).hasSize(1);
        assertThat(organizationRepository.findByPhone("+91 9876543210")).hasSize(1);
        assertThat(organizationRepository.findByIndustryIgnoreCase("software")).hasSize(1);
        assertThat(organizationRepository.findByCountryIgnoreCase("india")).hasSize(1);
        assertThat(organizationRepository.findByOwnerId(owner.getId())).hasSize(2);
        assertThat(organizationRepository.findAllByMemberUserId(memberUser.getId())).hasSize(2);
        assertThat(organizationRepository.findAllByMemberUserIdAndMembershipStatus(
                memberUser.getId(), OrganizationMemberStatus.ACTIVE))
                .extracting(Organization::getSlug)
                .containsExactly("org-alpha");

        // OrganizationMember queries
        assertThat(organizationMemberRepository.findByUserIdAndDefaultOrganizationTrue(memberUser.getId()))
                .get()
                .extracting(m -> m.getOrganization().getSlug())
                .isEqualTo("org-alpha");
        assertThat(organizationMemberRepository.findAllByUserIdWithOrganizationAndUser(memberUser.getId())).hasSize(2);
        assertThat(organizationMemberRepository.findByOrganizationIdAndUserIdWithRoles(
                orgAlpha.getId(), memberUser.getId()))
                .get()
                .satisfies(m -> assertThat(m.getMemberRoles()).hasSize(1));
        assertThat(organizationMemberRepository.countByOrganizationIdAndStatus(
                orgAlpha.getId(), OrganizationMemberStatus.ACTIVE)).isEqualTo(1);

        // Role queries (system vs org-scoped with matching code across orgs)
        assertThat(roleRepository.findByCodeAndOrganizationIsNull("ADMIN")).isPresent();
        assertThat(roleRepository.findByCodeAndOrganizationId("DEVELOPER", orgAlpha.getId())).isPresent();
        assertThat(roleRepository.findByCodeAndOrganizationId("DEVELOPER", orgBeta.getId())).isPresent();
        assertThat(roleRepository.findByOrganizationIdOrSystemRoleTrue(orgAlpha.getId()))
                .extracting(Role::getName)
                .containsExactlyInAnyOrder("System Admin", "Alpha Developer");
        assertThat(roleRepository.findByIdWithPermissions(systemAdminRole.getId()))
                .get()
                .satisfies(r -> assertThat(r.getRolePermissions()).hasSize(2));

        // MemberRole & RolePermission queries
        assertThat(memberRoleRepository.findByMemberIdWithRole(alphaMembership.getId()))
                .extracting(mr -> mr.getRole().getCode())
                .containsExactly("DEVELOPER");
        assertThat(memberRoleRepository.findByUserIdAndOrganizationIdWithRole(memberUser.getId(), orgAlpha.getId()))
                .hasSize(1);
        assertThat(rolePermissionRepository.findByRoleIdInWithPermission(
                Set.of(alphaDevRole.getId(), betaDevRole.getId()))).hasSize(3);

        // Permission resolution queries
        List<Permission> activeMemberPerms = permissionRepository.findAllByUserIdAndOrganizationIdAndMemberStatus(
                memberUser.getId(), orgAlpha.getId(), OrganizationMemberStatus.ACTIVE);
        assertThat(activeMemberPerms)
                .extracting(Permission::getCode)
                .containsExactlyInAnyOrder("api:read", "api:create");

        assertThat(permissionRepository.findAllByMemberId(betaMembership.getId()))
                .extracting(Permission::getCode)
                .containsExactly("api:read");
        assertThat(permissionRepository.findByResourceAndAction("api", "read")).hasSize(1);
    }

    @Test
    void shouldEnforceUniqueConstraintsAcrossTenantsAndMappings() {
        User owner = createUser("Constraint Owner", "constraint@apiaura.test", UserStatus.ACTIVE);
        Organization org = createOrganization("Constraint Org", "constraint-org", owner);

        Role duplicateOrgRole1 = createRole("Viewer", "VIEWER", false, org);
        entityManager.flush();

        assertThat(duplicateOrgRole1.getId()).isNotNull();

        Role duplicateOrgRole2 = new Role();
        duplicateOrgRole2.setName("Viewer Duplicate");
        duplicateOrgRole2.setCode("VIEWER");
        duplicateOrgRole2.setSystemRole(false);
        duplicateOrgRole2.setOrganization(org);

        assertThatThrownBy(() -> roleRepository.saveAndFlush(duplicateOrgRole2))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldEnforceUniqueSystemRoleCode() {
        createRole("Super Admin", "SUPER_ADMIN", true, null);
        entityManager.flush();

        Role duplicateSysRole = new Role();
        duplicateSysRole.setName("Super Admin Duplicate");
        duplicateSysRole.setCode("SUPER_ADMIN");
        duplicateSysRole.setSystemRole(true);

        assertThatThrownBy(() -> roleRepository.saveAndFlush(duplicateSysRole))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void shouldDeleteMemberRolesAndRolePermissionsCleanly() {
        User owner = createUser("Delete Owner", "delete-owner@apiaura.test", UserStatus.ACTIVE);
        User memberUser = createUser("Delete Member", "delete-member@apiaura.test", UserStatus.ACTIVE);
        Organization org = createOrganization("Delete Org", "delete-org", owner);
        OrganizationMember member = createMembership(org, memberUser, owner, OrganizationMemberStatus.ACTIVE, true);

        Role sysRole = createRole("Super Admin", "SUPER_ADMIN", true, null);
        Permission perm = createPermission("Delete APIs", "api:delete", "api", "delete");
        assignPermission(sysRole, perm);
        assignRole(member, sysRole, owner);
        entityManager.flush();
        entityManager.clear();

        memberRoleRepository.deleteByMemberIdAndRoleId(member.getId(), sysRole.getId());
        rolePermissionRepository.deleteByRoleIdAndPermissionId(sysRole.getId(), perm.getId());
        entityManager.flush();

        assertThat(memberRoleRepository.existsByMemberIdAndRoleId(member.getId(), sysRole.getId())).isFalse();
        assertThat(rolePermissionRepository.existsByRoleIdAndPermissionId(sysRole.getId(), perm.getId())).isFalse();
    }

    private User createUser(String name, String email, UserStatus status) {
        User user = new User();
        user.setName(name);
        user.setEmail(email);
        user.setPasswordHash("$2a$10$dummyhashedpasswordvalueforverification");
        user.setStatus(status);
        return userRepository.save(user);
    }

    private Organization createOrganization(String name, String slug, User owner) {
        Organization org = new Organization();
        org.setName(name);
        org.setSlug(slug);
        org.setOwner(owner);
        org.setStatus(OrganizationStatus.ACTIVE);
        return organizationRepository.save(org);
    }

    private OrganizationMember createMembership(
            Organization org,
            User user,
            User invitedBy,
            OrganizationMemberStatus status,
            boolean isDefault
    ) {
        OrganizationMember member = new OrganizationMember();
        member.setOrganization(org);
        member.setUser(user);
        member.setInvitedBy(invitedBy);
        member.setStatus(status);
        member.setDefaultOrganization(isDefault);
        if (status == OrganizationMemberStatus.ACTIVE) {
            member.setJoinedAt(Instant.now());
        }
        return organizationMemberRepository.save(member);
    }

    private Permission createPermission(String name, String code, String resource, String action) {
        Permission permission = new Permission();
        permission.setName(name);
        permission.setCode(code);
        permission.setResource(resource);
        permission.setAction(action);
        return permissionRepository.save(permission);
    }

    private Role createRole(String name, String code, boolean systemRole, Organization organization) {
        Role role = new Role();
        role.setName(name);
        role.setCode(code);
        role.setSystemRole(systemRole);
        role.setOrganization(organization);
        return roleRepository.save(role);
    }

    private MemberRole assignRole(OrganizationMember member, Role role, User assignedBy) {
        MemberRole memberRole = new MemberRole();
        memberRole.setMember(member);
        memberRole.setRole(role);
        memberRole.setAssignedBy(assignedBy);
        return memberRoleRepository.save(memberRole);
    }

    private RolePermission assignPermission(Role role, Permission permission) {
        RolePermission rolePermission = new RolePermission();
        rolePermission.setRole(role);
        rolePermission.setPermission(permission);
        return rolePermissionRepository.save(rolePermission);
    }
}
