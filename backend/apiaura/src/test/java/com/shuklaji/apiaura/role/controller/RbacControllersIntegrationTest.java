package com.shuklaji.apiaura.role.controller;

import com.shuklaji.apiaura.common.config.CorsConfig;
import com.shuklaji.apiaura.common.config.SecurityConfig;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.GlobalExceptionHandler;
import com.shuklaji.apiaura.common.security.CustomUserDetailsService;
import com.shuklaji.apiaura.common.security.JwtAuthenticationFilter;
import com.shuklaji.apiaura.common.security.JwtService;
import com.shuklaji.apiaura.common.security.JwtTokenResolver;
import com.shuklaji.apiaura.common.security.RestAccessDeniedHandler;
import com.shuklaji.apiaura.common.security.RestAuthenticationEntryPoint;
import com.shuklaji.apiaura.common.security.SecurityErrorResponseWriter;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.permission.controller.PermissionController;
import com.shuklaji.apiaura.permission.dto.response.PermissionResponse;
import com.shuklaji.apiaura.permission.service.PermissionService;
import com.shuklaji.apiaura.role.dto.response.MemberRoleResponse;
import com.shuklaji.apiaura.role.dto.response.RbacContextResponse;
import com.shuklaji.apiaura.role.dto.response.RoleResponse;
import com.shuklaji.apiaura.role.service.MemberRoleService;
import com.shuklaji.apiaura.role.service.RbacQueryService;
import com.shuklaji.apiaura.role.service.RolePermissionService;
import com.shuklaji.apiaura.role.service.RoleService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = RbacControllersIntegrationTest.TestConfig.class)
@TestPropertySource(properties = {
        "security.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef",
        "security.jwt.access-token-expiration=900000",
        "security.jwt.refresh-token-expiration=604800000",
        "security.jwt.issuer=apiaura",
        "security.jwt.audience=apiaura-api",
        "security.jwt.clock-skew-seconds=30",
        "security.cors.allowed-origins=http://localhost:4200"
})
class RbacControllersIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;
    @MockitoBean
    private PermissionService permissionService;
    @MockitoBean
    private RoleService roleService;
    @MockitoBean
    private RolePermissionService rolePermissionService;
    @MockitoBean
    private MemberRoleService memberRoleService;
    @MockitoBean
    private RbacQueryService rbacQueryService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void shouldRequireAuthenticationForRbacEndpoints() throws Exception {
        mockMvc.perform(get("/roles"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void shouldAllowAuthenticatedViewerToReadOwnRbacContextButBlockAdminMutations() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = mockUser(userId, orgId, "VIEWER", Set.of("api:read"));

        when(rbacQueryService.getCurrentUserContext()).thenReturn(RbacContextResponse.builder()
                .userId(userId)
                .email("viewer@apiaura.test")
                .organizationId(orgId)
                .roles(Set.of("VIEWER"))
                .permissions(Set.of("api:read"))
                .build());

        mockMvc.perform(get("/rbac/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.userId").value(userId.toString()))
                .andExpect(jsonPath("$.data.roles[0]").value("VIEWER"));

        mockMvc.perform(post("/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Viewer Hack",
                                  "code": "HACK"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldAllowOrgAdminToCreateRoleAndManageAssignmentsButBlockGlobalPermissionCreation() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID targetUserId = UUID.randomUUID();
        UUID roleId = UUID.randomUUID();
        UUID permId = UUID.randomUUID();

        String token = mockUser(adminId, orgId, "ADMIN", Set.of("role:create", "role:update"));

        when(roleService.create(any())).thenReturn(RoleResponse.builder()
                .id(roleId)
                .name("QA Engineer")
                .code("QA_ENGINEER")
                .systemRole(false)
                .organizationId(orgId)
                .build());

        mockMvc.perform(post("/roles")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "QA Engineer",
                                  "code": "QA_ENGINEER",
                                  "systemRole": false
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.code").value("QA_ENGINEER"));

        when(rolePermissionService.setRolePermissions(roleId, List.of(permId)))
                .thenReturn(List.of(PermissionResponse.builder()
                        .id(permId)
                        .code("api:read")
                        .name("Read APIs")
                        .build()));

        mockMvc.perform(put("/roles/{roleId}/permissions", roleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "permissionIds": ["%s"]
                                }
                                """.formatted(permId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].code").value("api:read"));

        when(memberRoleService.assignRole(orgId, targetUserId, roleId))
                .thenReturn(MemberRoleResponse.builder()
                        .userId(targetUserId)
                        .organizationId(orgId)
                        .roleId(roleId)
                        .roleCode("QA_ENGINEER")
                        .assignedAt(Instant.now())
                        .build());

        mockMvc.perform(put("/organizations/{orgId}/members/{userId}/roles/{roleId}", orgId, targetUserId, roleId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.roleCode").value("QA_ENGINEER"));

        // Global permission creation requires SUPER_ADMIN or permission:create
        mockMvc.perform(post("/permissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Execute Workflow",
                                  "code": "workflow:execute",
                                  "resource": "workflow",
                                  "action": "execute"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldAllowSuperAdminToCreatePermissionAndValidateBadPayload() throws Exception {
        UUID superAdminId = UUID.randomUUID();
        String token = mockUser(superAdminId, null, "SUPER_ADMIN", Set.of("*"));

        when(permissionService.create(any())).thenReturn(PermissionResponse.builder()
                .id(UUID.randomUUID())
                .name("Execute Workflow")
                .code("workflow:execute")
                .resource("workflow")
                .action("execute")
                .build());

        mockMvc.perform(post("/permissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Execute Workflow",
                                  "code": "workflow:execute",
                                  "resource": "workflow",
                                  "action": "execute"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.code").value("workflow:execute"));

        // Validation failure on wildcard/invalid code
        mockMvc.perform(post("/permissions")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Bad Perm",
                                  "code": "*",
                                  "resource": "*",
                                  "action": "*"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.code").isNotEmpty());
    }

    private String mockUser(UUID userId, UUID orgId, String roleCode, Set<String> permissions) {
        Set<SimpleGrantedAuthority> authorities = new java.util.LinkedHashSet<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + roleCode));
        authorities.add(new SimpleGrantedAuthority(roleCode));
        permissions.forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));

        UserPrincipal principal = new UserPrincipal(
                userId,
                roleCode.toLowerCase() + "@apiaura.test",
                roleCode,
                null,
                UserStatus.ACTIVE,
                orgId,
                Set.of(roleCode),
                permissions,
                authorities
        );
        when(customUserDetailsService.loadUserPrincipalForJwt(eq(userId), any(), any()))
                .thenReturn(principal);
        return jwtService.generateAccessToken(userId, orgId);
    }

    @Configuration
    @EnableWebMvc
    @Import({
            SecurityConfig.class,
            CorsConfig.class,
            JwtService.class,
            JwtTokenResolver.class,
            JwtAuthenticationFilter.class,
            SecurityErrorResponseWriter.class,
            RestAuthenticationEntryPoint.class,
            RestAccessDeniedHandler.class,
            GlobalExceptionHandler.class,
            PermissionController.class,
            RoleController.class,
            RbacController.class
    })
    static class TestConfig {

        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }
    }
}
