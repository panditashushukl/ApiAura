package com.shuklaji.apiaura.common.init;

import com.shuklaji.apiaura.auth.dto.request.LoginRequest;
import com.shuklaji.apiaura.auth.dto.response.AuthResponse;
import com.shuklaji.apiaura.auth.service.AuthService;
import com.shuklaji.apiaura.common.config.AdminProperties;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.security.CustomUserDetailsService;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.organization.repository.OrganizationMemberRepository;
import com.shuklaji.apiaura.organization.repository.OrganizationRepository;
import com.shuklaji.apiaura.permission.repository.PermissionRepository;
import com.shuklaji.apiaura.role.repository.MemberRoleRepository;
import com.shuklaji.apiaura.role.repository.RoleRepository;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = {
        "security.admin.email=bootstrap-superadmin@apiaura.test",
        "security.admin.password=BootstrapPass123!",
        "security.admin.name=Bootstrap Super Admin",
        "security.admin.organization-name=Bootstrap Platform",
        "security.admin.organization-slug=bootstrap-platform"
})
@Transactional
class SuperAdminBootstrapPostgresIntegrationTest {

    @Autowired
    private AdminProperties adminProperties;
    @Autowired
    private PermissionRepository permissionRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private com.shuklaji.apiaura.permission.repository.RolePermissionRepository rolePermissionRepository;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private OrganizationRepository organizationRepository;
    @Autowired
    private OrganizationMemberRepository organizationMemberRepository;
    @Autowired
    private MemberRoleRepository memberRoleRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    @Autowired
    private CustomUserDetailsService customUserDetailsService;
    @Autowired
    private AuthService authService;
    @Autowired
    private EntityManager entityManager;

    @Test
    void shouldIdempotentlyInjectSuperAdminAndAuthenticateSuccessfully() {
        SuperAdminBootstrapInitializer initializer = new SuperAdminBootstrapInitializer(
                adminProperties,
                permissionRepository,
                roleRepository,
                rolePermissionRepository,
                userRepository,
                organizationRepository,
                organizationMemberRepository,
                memberRoleRepository,
                passwordEncoder
        );

        initializer.seed();
        initializer.seed();
        entityManager.flush();
        entityManager.clear();

        User superAdmin = userRepository.findByEmailIgnoreCase("bootstrap-superadmin@apiaura.test")
                .orElseThrow();
        assertThat(superAdmin.getStatus()).isEqualTo(UserStatus.ACTIVE);
        assertThat(roleRepository.findByCodeAndOrganizationIsNull("SUPER_ADMIN")).isPresent();
        assertThat(roleRepository.findByCodeAndOrganizationIsNull("ADMIN")).isPresent();
        assertThat(roleRepository.findByCodeAndOrganizationIsNull("GUEST")).isPresent();
        assertThat(permissionRepository.findByCode("workspace_member:read")).isEmpty();
        assertThat(permissionRepository.findByCode("project:read")).isPresent();
        assertThat(permissionRepository.findByCode("project_member:read")).isPresent();
        assertThat(permissionRepository.findByCode("ai:execute")).isPresent();
        assertThat(organizationRepository.findBySlugIgnoreCase("bootstrap-platform")).isPresent();

        UserPrincipal principal = customUserDetailsService.loadUserPrincipalForJwt(
                superAdmin.getId(),
                null,
                null
        );
        assertThat(principal.getRoles()).contains("SUPER_ADMIN");
        assertThat(principal.getOrganizationId()).isNotNull();

        LoginRequest loginRequest = new LoginRequest();
        loginRequest.setEmail("bootstrap-superadmin@apiaura.test");
        loginRequest.setPassword("BootstrapPass123!");
        AuthResponse session = authService.login(loginRequest);

        assertThat(session.getAccessToken()).isNotBlank();
        assertThat(session.getRefreshToken()).isNotBlank();
        assertThat(session.getUser().getRoles()).contains("SUPER_ADMIN");
    }
}
