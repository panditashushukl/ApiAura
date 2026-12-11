package com.shuklaji.apiaura.user.controller;

import com.shuklaji.apiaura.common.config.CorsConfig;
import com.shuklaji.apiaura.common.config.SecurityConfig;
import com.shuklaji.apiaura.common.enums.OrganizationMemberStatus;
import com.shuklaji.apiaura.common.enums.OrganizationStatus;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.GlobalExceptionHandler;
import com.shuklaji.apiaura.common.response.PageResponse;
import com.shuklaji.apiaura.common.security.CustomUserDetailsService;
import com.shuklaji.apiaura.common.security.JwtAuthenticationFilter;
import com.shuklaji.apiaura.common.security.JwtService;
import com.shuklaji.apiaura.common.security.JwtTokenResolver;
import com.shuklaji.apiaura.common.security.RestAccessDeniedHandler;
import com.shuklaji.apiaura.common.security.RestAuthenticationEntryPoint;
import com.shuklaji.apiaura.common.security.SecurityErrorResponseWriter;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.organization.controller.OrganizationController;
import com.shuklaji.apiaura.organization.controller.OrganizationMemberController;
import com.shuklaji.apiaura.organization.dto.response.OrganizationMemberResponse;
import com.shuklaji.apiaura.organization.dto.response.OrganizationResponse;
import com.shuklaji.apiaura.organization.service.OrganizationMemberService;
import com.shuklaji.apiaura.organization.service.OrganizationService;
import com.shuklaji.apiaura.role.service.RbacAccessGuard;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.service.UserService;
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

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = UserAndOrganizationControllersTest.TestConfig.class)
@TestPropertySource(properties = {
        "security.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef",
        "security.jwt.access-token-expiration=900000",
        "security.jwt.refresh-token-expiration=604800000",
        "security.jwt.issuer=apiaura",
        "security.jwt.audience=apiaura-api",
        "security.jwt.clock-skew-seconds=30",
        "security.cors.allowed-origins=http://localhost:4200"
})
class UserAndOrganizationControllersTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;
    @MockitoBean
    private UserService userService;
    @MockitoBean
    private OrganizationService organizationService;
    @MockitoBean
    private OrganizationMemberService organizationMemberService;
    @MockitoBean(name = "rbacAccessGuard")
    private RbacAccessGuard rbacAccessGuard;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @Test
    void shouldAllowSelfProfileAndCreateOrganizationForAuthenticatedUser() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = mockPrincipal(userId, orgId, "USER", Set.of());

        when(userService.getCurrentProfile()).thenReturn(UserResponse.builder()
                .id(userId)
                .name("Regular User")
                .email("user@apiaura.test")
                .status(UserStatus.ACTIVE)
                .build());

        mockMvc.perform(get("/users/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("user@apiaura.test"));

        when(rbacAccessGuard.isSelf(userId)).thenReturn(true);
        when(userService.getById(userId)).thenReturn(UserResponse.builder()
                .id(userId)
                .name("Regular User")
                .build());

        mockMvc.perform(get("/users/{userId}", userId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id").value(userId.toString()));

        when(organizationService.create(eq(userId), any())).thenReturn(OrganizationResponse.builder()
                .id(orgId)
                .name("My Startup")
                .slug("my-startup")
                .status(OrganizationStatus.ACTIVE)
                .ownerId(userId)
                .build());

        mockMvc.perform(post("/organizations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "My Startup",
                                  "slug": "my-startup"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.slug").value("my-startup"));

        // Non-admin user cannot invoke admin-only user creation
        mockMvc.perform(post("/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Other User",
                                  "email": "other@apiaura.test",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void shouldSupportFullAdminCrudOnUsersOrganizationsAndMembers() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();
        String token = mockPrincipal(adminId, orgId, "ADMIN", Set.of("user:create", "user:read"));

        when(userService.create(any())).thenReturn(UserResponse.builder()
                .id(userId)
                .name("Created User")
                .email("created@apiaura.test")
                .organizationId(orgId)
                .status(UserStatus.ACTIVE)
                .build());

        mockMvc.perform(post("/users")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Created User",
                                  "email": "created@apiaura.test",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.email").value("created@apiaura.test"));

        when(userService.searchPaged(null, null, null, 0, 20))
                .thenReturn(PageResponse.<UserResponse>builder()
                        .content(List.of(UserResponse.builder().id(userId).email("created@apiaura.test").build()))
                        .page(0)
                        .size(20)
                        .totalElements(1)
                        .totalPages(1)
                        .first(true)
                        .last(true)
                        .build());

        mockMvc.perform(get("/users/paged")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalElements").value(1));

        when(userService.updateStatus(userId, UserStatus.SUSPENDED))
                .thenReturn(UserResponse.builder().id(userId).status(UserStatus.SUSPENDED).build());

        mockMvc.perform(patch("/users/{userId}/status", userId)
                        .param("status", "SUSPENDED")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("SUSPENDED"));

        when(organizationMemberService.addMember(eq(orgId), any()))
                .thenReturn(OrganizationMemberResponse.builder()
                        .organizationId(orgId)
                        .userId(userId)
                        .status(OrganizationMemberStatus.ACTIVE)
                        .build());

        mockMvc.perform(post("/organizations/{orgId}/members", orgId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "%s"
                                }
                                """.formatted(userId)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.userId").value(userId.toString()));

        mockMvc.perform(delete("/organizations/{orgId}/members/{userId}", orgId, userId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }

    @Test
    void shouldValidateBadOrganizationAndUserPayloadsWith400() throws Exception {
        UUID adminId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();
        String token = mockPrincipal(adminId, orgId, "ADMIN", Set.of());

        mockMvc.perform(post("/organizations")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "A",
                                  "slug": "invalid slug!"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.name").isNotEmpty())
                .andExpect(jsonPath("$.validationErrors.slug").isNotEmpty());
    }

    private String mockPrincipal(UUID userId, UUID orgId, String roleCode, Set<String> permissions) {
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
            UserController.class,
            OrganizationController.class,
            OrganizationMemberController.class
    })
    static class TestConfig {

        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }
    }
}
