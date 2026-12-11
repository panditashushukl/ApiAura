package com.shuklaji.apiaura.auth.controller;

import com.shuklaji.apiaura.auth.dto.response.AuthResponse;
import com.shuklaji.apiaura.auth.service.AuthCookieManager;
import com.shuklaji.apiaura.auth.service.AuthService;
import com.shuklaji.apiaura.common.config.CorsConfig;
import com.shuklaji.apiaura.common.config.JwtProperties;
import com.shuklaji.apiaura.common.config.SecurityConfig;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.GlobalExceptionHandler;
import com.shuklaji.apiaura.common.exception.UnauthorizedException;
import com.shuklaji.apiaura.common.security.CustomUserDetailsService;
import com.shuklaji.apiaura.common.security.JwtAuthenticationFilter;
import com.shuklaji.apiaura.common.security.JwtService;
import com.shuklaji.apiaura.common.security.JwtTokenResolver;
import com.shuklaji.apiaura.common.security.RestAccessDeniedHandler;
import com.shuklaji.apiaura.common.security.RestAuthenticationEntryPoint;
import com.shuklaji.apiaura.common.security.SecurityErrorResponseWriter;
import com.shuklaji.apiaura.common.security.UserPrincipal;
import com.shuklaji.apiaura.role.service.RbacAccessGuard;
import com.shuklaji.apiaura.user.controller.UserController;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.service.UserService;
import jakarta.servlet.http.Cookie;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = AuthControllerIntegrationTest.TestConfig.class)
@TestPropertySource(properties = {
        "security.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef",
        "security.jwt.access-token-expiration=900000",
        "security.jwt.refresh-token-expiration=604800000",
        "security.jwt.issuer=apiaura",
        "security.jwt.audience=apiaura-api",
        "security.jwt.clock-skew-seconds=30",
        "security.jwt.cookie-secure=true",
        "security.jwt.cookie-same-site=Lax",
        "security.cors.allowed-origins=http://localhost:4200"
})
class AuthControllerIntegrationTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtProperties jwtProperties;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;
    @MockitoBean
    private AuthService authService;
    @MockitoBean
    private UserService userService;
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
    void shouldRegisterAndSetHttpOnlySecureSameSiteCookies() throws Exception {
        UUID userId = UUID.randomUUID();
        String accessToken = jwtService.generateAccessToken(userId);
        AuthResponse authResponse = AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken("opaque-refresh-1")
                .expiresIn(900L)
                .user(UserResponse.builder()
                        .id(userId)
                        .name("Developer User")
                        .email("dev@apiaura.com")
                        .status(UserStatus.ACTIVE)
                        .roles(List.of())
                        .permissions(List.of())
                        .build())
                .build();

        when(authService.register(any())).thenReturn(authResponse);

        MvcResult result = mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Developer User",
                                  "email": "dev@apiaura.com",
                                  "password": "Password123!",
                                  "mobileNumber": "+1234567890"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.accessToken").value(accessToken))
                .andExpect(jsonPath("$.data.refreshToken").value("opaque-refresh-1"))
                .andExpect(jsonPath("$.data.user.email").value("dev@apiaura.com"))
                .andReturn();

        List<String> cookies = result.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(cookies).hasSize(2);
        assertThat(cookies).anySatisfy(c -> assertThat(c)
                .contains("accessToken=" + accessToken)
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Lax")
                .contains("Max-Age=900"));
        assertThat(cookies).anySatisfy(c -> assertThat(c)
                .contains("refreshToken=opaque-refresh-1")
                .contains("HttpOnly")
                .contains("Secure")
                .contains("SameSite=Lax")
                .contains("Max-Age=604800"));
    }

    @Test
    void shouldLoginAndAutoAuthenticateSubsequentMeRequestAndRefreshWithoutCredentials() throws Exception {
        UUID userId = UUID.randomUUID();
        String accessToken = jwtService.generateAccessToken(userId);
        UserResponse profile = UserResponse.builder()
                .id(userId)
                .name("Developer")
                .email("dev@apiaura.com")
                .status(UserStatus.ACTIVE)
                .build();

        AuthResponse loginResponse = AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken("refresh-1")
                .expiresIn(900L)
                .user(profile)
                .build();

        when(authService.login(any())).thenReturn(loginResponse);

        mockMvc.perform(post("/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "email": "dev@apiaura.com",
                                  "password": "Password123!"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.email").value("dev@apiaura.com"));

        // Simulates Angular startup checkAuth() -> GET /users/me with accessToken cookie
        UserPrincipal principal = new UserPrincipal(
                userId,
                "dev@apiaura.com",
                "Developer",
                null,
                UserStatus.ACTIVE,
                null,
                Set.of(),
                Set.of(),
                Set.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        when(customUserDetailsService.loadUserPrincipalForJwt(eq(userId), any(), any())).thenReturn(principal);
        when(userService.getCurrentProfile()).thenReturn(profile);

        mockMvc.perform(get("/users/me")
                        .cookie(new Cookie(jwtProperties.getAccessTokenCookieName(), accessToken)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("dev@apiaura.com"));

        // Simulates expired accessToken cookie + valid refreshToken cookie -> POST /auth/refresh
        String rotatedAccessToken = jwtService.generateAccessToken(userId);
        when(authService.refresh("refresh-1")).thenReturn(AuthResponse.builder()
                .accessToken(rotatedAccessToken)
                .refreshToken("refresh-2")
                .expiresIn(900L)
                .user(profile)
                .build());

        MvcResult refreshResult = mockMvc.perform(post("/auth/refresh")
                        .cookie(
                                new Cookie("accessToken", "expired.jwt.token"),
                                new Cookie("refreshToken", "refresh-1")
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.accessToken").value(rotatedAccessToken))
                .andExpect(jsonPath("$.data.refreshToken").value("refresh-2"))
                .andReturn();

        List<String> rotatedCookies = refreshResult.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(rotatedCookies).anySatisfy(c -> assertThat(c).contains("refreshToken=refresh-2"));
    }

    @Test
    void shouldClearCookiesWhenRefreshFailsOrUserLogsOut() throws Exception {
        when(authService.refresh("expired-refresh"))
                .thenThrow(new UnauthorizedException("Refresh token has expired"));

        MvcResult failedRefresh = mockMvc.perform(post("/auth/refresh")
                        .cookie(new Cookie("refreshToken", "expired-refresh")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Refresh token has expired"))
                .andReturn();

        List<String> clearedOnFail = failedRefresh.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(clearedOnFail).hasSize(2);
        assertThat(clearedOnFail).allSatisfy(c -> assertThat(c).contains("Max-Age=0"));

        UUID userId = UUID.randomUUID();
        String accessToken = jwtService.generateAccessToken(userId);
        MvcResult logoutResult = mockMvc.perform(post("/auth/logout")
                        .cookie(
                                new Cookie("accessToken", accessToken),
                                new Cookie("refreshToken", "refresh-2")
                        ))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andReturn();

        verify(authService).logout("refresh-2", accessToken);
        List<String> clearedOnLogout = logoutResult.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        assertThat(clearedOnLogout).hasSize(2);
        assertThat(clearedOnLogout).allSatisfy(c -> assertThat(c).contains("Max-Age=0"));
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
            AuthCookieManager.class,
            AuthController.class,
            UserController.class
    })
    static class TestConfig {

        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }
    }
}
