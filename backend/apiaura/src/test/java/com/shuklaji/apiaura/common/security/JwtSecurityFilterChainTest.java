package com.shuklaji.apiaura.common.security;

import com.shuklaji.apiaura.common.config.CorsConfig;
import com.shuklaji.apiaura.common.config.JwtProperties;
import com.shuklaji.apiaura.common.config.SecurityConfig;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.logging.MdcTracingFilter;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.web.SpringJUnitWebConfig;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringJUnitWebConfig(classes = JwtSecurityFilterChainTest.TestWebSecurityConfig.class)
@TestPropertySource(properties = {
        "security.jwt.secret=0123456789abcdef0123456789abcdef0123456789abcdef",
        "security.jwt.access-token-expiration=900000",
        "security.jwt.refresh-token-expiration=604800000",
        "security.jwt.issuer=apiaura",
        "security.jwt.audience=apiaura-api",
        "security.jwt.clock-skew-seconds=30",
        "security.cors.allowed-origins=http://localhost:4200"
})
class JwtSecurityFilterChainTest {

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private JwtService jwtService;

    @Autowired
    private JwtProperties jwtProperties;

    @Autowired
    private TokenRevocationValidator tokenRevocationValidator;

    @Autowired
    private FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration;

    @MockitoBean
    private CustomUserDetailsService customUserDetailsService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(new MdcTracingFilter())
                .apply(SecurityMockMvcConfigurers.springSecurity())
                .build();
    }

    @AfterEach
    void verifyMdcCleaned() {
        assertThat(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)).isNull();
        assertThat(MDC.get(JwtAuthenticationFilter.MDC_ORG_ID)).isNull();
    }

    @Test
    void shouldDisableStandaloneServletRegistrationForJwtFilter() {
        assertThat(jwtFilterRegistration.isEnabled()).isFalse();
    }

    @Test
    void shouldReturn401WithStandardErrorResponseAndHeadersWhenUnauthenticated() throws Exception {
        mockMvc.perform(get("/protected/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, "Bearer realm=\"apiaura\""))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("X-Frame-Options", "DENY"))
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").value("Authentication required"))
                .andExpect(jsonPath("$.path").value("/protected/me"))
                .andExpect(jsonPath("$.timestamp").isNotEmpty());
    }

    @Test
    void shouldAuthenticateViaHttpOnlyCookieAndPopulateSecurityContextAndMdc() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID orgId = UUID.randomUUID();

        UserPrincipal principal = new UserPrincipal(
                userId,
                "dev@apiaura.com",
                "Developer",
                null,
                UserStatus.ACTIVE,
                orgId,
                Set.of("ADMIN"),
                Set.of("api:read"),
                Set.of(
                        new SimpleGrantedAuthority("ROLE_ADMIN"),
                        new SimpleGrantedAuthority("ADMIN"),
                        new SimpleGrantedAuthority("api:read")
                )
        );
        when(customUserDetailsService.loadUserPrincipalForJwt(userId, null, orgId))
                .thenReturn(principal);

        String token = jwtService.generateAccessToken(userId, orgId);

        mockMvc.perform(get("/protected/me")
                        .cookie(new Cookie(jwtProperties.getAccessTokenCookieName(), token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()))
                .andExpect(jsonPath("$.orgId").value(orgId.toString()))
                .andExpect(jsonPath("$.mdcUserId").value(userId.toString()))
                .andExpect(jsonPath("$.mdcOrgId").value(orgId.toString()));

        mockMvc.perform(get("/protected/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());

        mockMvc.perform(get("/protected/api-read")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk());
    }

    @Test
    void shouldReturn403WhenAuthenticatedUserLacksRoleOrRequestedOrganizationAccess() throws Exception {
        UUID userId = UUID.randomUUID();
        UUID defaultOrgId = UUID.randomUUID();
        UUID otherOrgId = UUID.randomUUID();

        UserPrincipal viewer = new UserPrincipal(
                userId,
                "viewer@apiaura.com",
                "Viewer",
                null,
                UserStatus.ACTIVE,
                defaultOrgId,
                Set.of("VIEWER"),
                Set.of("api:read"),
                Set.of(
                        new SimpleGrantedAuthority("ROLE_VIEWER"),
                        new SimpleGrantedAuthority("api:read")
                )
        );

        when(customUserDetailsService.loadUserPrincipalForJwt(userId, null, null))
                .thenReturn(viewer);
        when(customUserDetailsService.loadUserPrincipalForJwt(userId, otherOrgId, null))
                .thenThrow(new OrganizationAccessDeniedException(
                        "Access denied: active membership in the requested organization is required"
                ));

        String token = jwtService.generateAccessToken(userId);

        mockMvc.perform(get("/protected/admin")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/protected/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(JwtAuthenticationFilter.ORGANIZATION_ID_HEADER, otherOrgId.toString()))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.message").value(
                        "Access denied: active membership in the requested organization is required"
                ));
    }

    @Test
    void shouldReturn400WhenOrganizationHeaderIsNotValidUuid() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(userId);

        mockMvc.perform(get("/protected/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .header(JwtAuthenticationFilter.ORGANIZATION_ID_HEADER, "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value("Bad Request"));
    }

    @Test
    void shouldAllowPublicRefreshEndpointEvenWhenInvalidOrExpiredAccessCookieIsPresent() throws Exception {
        mockMvc.perform(post("/auth/refresh")
                        .cookie(new Cookie("accessToken", "invalid.jwt.cookie")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.refreshed").value(true));

        mockMvc.perform(get("/protected/me")
                        .cookie(new Cookie("accessToken", "invalid.jwt.cookie")))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        HttpHeaders.WWW_AUTHENTICATE,
                        "Bearer realm=\"apiaura\", error=\"invalid_token\", error_description=\"Malformed access token\""
                ))
                .andExpect(jsonPath("$.message").value("Malformed access token"));
    }

    @Test
    void shouldPopulatePrincipalOnAuthLogoutAllWhenValidTokenIsPresent() throws Exception {
        UUID userId = UUID.randomUUID();
        UserPrincipal principal = new UserPrincipal(
                userId,
                "user@apiaura.com",
                "User",
                null,
                UserStatus.ACTIVE,
                null,
                Set.of(),
                Set.of(),
                Set.of(new SimpleGrantedAuthority("ROLE_USER"))
        );
        when(customUserDetailsService.loadUserPrincipalForJwt(userId, null, null))
                .thenReturn(principal);

        String token = jwtService.generateAccessToken(userId);

        mockMvc.perform(post("/auth/logout-all")
                        .cookie(new Cookie("accessToken", token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(userId.toString()));
    }

    @Test
    void shouldRejectRevokedAccessTokenWith401() throws Exception {
        UUID userId = UUID.randomUUID();
        String token = jwtService.generateAccessToken(userId);
        JwtClaimsPayload claims = jwtService.parseAndValidateAccessToken(token);
        tokenRevocationValidator.revokeToken(claims.tokenId(), Instant.now().plusSeconds(60));

        mockMvc.perform(get("/protected/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("Access token has been revoked"));
    }

    @Test
    void shouldAllowCredentialedCorsPreflightFromConfiguredOrigin() throws Exception {
        mockMvc.perform(options("/protected/me")
                        .header(HttpHeaders.ORIGIN, "http://localhost:4200")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "Authorization,X-Organization-Id"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:4200"))
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS, "true"));
    }

    @Test
    void shouldRejectDisallowedCorsOriginAndReturn401WithTraceIdForExpiredTokenOrInactiveUser() throws Exception {
        mockMvc.perform(options("/protected/me")
                        .header(HttpHeaders.ORIGIN, "https://evil.example")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isForbidden())
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN));

        Instant now = Instant.now();
        String expiredToken = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(UUID.randomUUID().toString())
                .issuer(jwtProperties.getIssuer())
                .audience().add(jwtProperties.getAudience()).and()
                .issuedAt(Date.from(now.minusSeconds(1200)))
                .expiration(Date.from(now.minusSeconds(120)))
                .claim(JwtService.CLAIM_TOKEN_TYPE, JwtService.TOKEN_TYPE_ACCESS)
                .signWith(Keys.hmacShaKeyFor(jwtProperties.resolveSigningKeyBytes()), Jwts.SIG.HS256)
                .compact();

        mockMvc.perform(get("/protected/me")
                        .header(MdcTracingFilter.TRACE_ID_HEADER, "trace-expired-123")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + expiredToken))
                .andExpect(status().isUnauthorized())
                .andExpect(header().string(
                        HttpHeaders.WWW_AUTHENTICATE,
                        "Bearer realm=\"apiaura\", error=\"invalid_token\", error_description=\"Access token has expired\""
                ))
                .andExpect(jsonPath("$.message").value("Access token has expired"))
                .andExpect(jsonPath("$.traceId").value("trace-expired-123"));

        UUID suspendedUserId = UUID.randomUUID();
        when(customUserDetailsService.loadUserPrincipalForJwt(suspendedUserId, null, null))
                .thenThrow(new JwtValidationException(
                        JwtAuthenticationErrorCode.USER_INACTIVE,
                        "User account is suspended"
                ));

        String validTokenForSuspendedUser = jwtService.generateAccessToken(suspendedUserId);
        mockMvc.perform(get("/protected/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + validTokenForSuspendedUser))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message").value("User account is suspended"));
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
            TestSecurityController.class
    })
    static class TestWebSecurityConfig {

        @Bean
        ObjectMapper objectMapper() {
            return JsonMapper.builder().build();
        }
    }

    @RestController
    static class TestSecurityController {

        @GetMapping("/protected/me")
        Map<String, String> me() {
            return Map.of(
                    "userId", SecurityUtils.getCurrentUserId().toString(),
                    "orgId", SecurityUtils.getCurrentOrganizationId().map(UUID::toString).orElse(""),
                    "mdcUserId", String.valueOf(MDC.get(JwtAuthenticationFilter.MDC_USER_ID)),
                    "mdcOrgId", String.valueOf(MDC.get(JwtAuthenticationFilter.MDC_ORG_ID))
            );
        }

        @PreAuthorize("hasRole('ADMIN')")
        @GetMapping("/protected/admin")
        Map<String, Boolean> adminOnly() {
            return Map.of("ok", true);
        }

        @PreAuthorize("hasAuthority('api:read')")
        @GetMapping("/protected/api-read")
        Map<String, Boolean> apiReadOnly() {
            return Map.of("ok", true);
        }

        @PostMapping("/auth/refresh")
        Map<String, Boolean> refresh() {
            return Map.of("refreshed", true);
        }

        @PostMapping("/auth/logout-all")
        Map<String, String> logoutAll() {
            return Map.of("userId", SecurityUtils.getCurrentUserId().toString());
        }
    }
}
