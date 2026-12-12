package com.shuklaji.apiaura.auth.service;

import com.shuklaji.apiaura.auth.dto.request.ForgotPasswordRequest;
import com.shuklaji.apiaura.auth.dto.request.LoginRequest;
import com.shuklaji.apiaura.auth.dto.request.RegisterRequest;
import com.shuklaji.apiaura.auth.dto.request.ResetPasswordRequest;
import com.shuklaji.apiaura.auth.dto.response.AuthResponse;
import com.shuklaji.apiaura.auth.entity.PasswordResetToken;
import com.shuklaji.apiaura.auth.entity.RefreshToken;
import com.shuklaji.apiaura.auth.repository.PasswordResetTokenRepository;
import com.shuklaji.apiaura.auth.repository.RefreshTokenRepository;
import com.shuklaji.apiaura.common.config.JwtProperties;
import com.shuklaji.apiaura.common.enums.UserStatus;
import com.shuklaji.apiaura.common.exception.BadRequestException;
import com.shuklaji.apiaura.common.exception.UnauthorizedException;
import com.shuklaji.apiaura.common.security.InMemoryTokenRevocationStore;
import com.shuklaji.apiaura.common.security.JwtClaimsPayload;
import com.shuklaji.apiaura.common.security.JwtService;
import com.shuklaji.apiaura.organization.dto.request.CreateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationResponse;
import com.shuklaji.apiaura.organization.service.OrganizationService;
import com.shuklaji.apiaura.project.dto.request.CreateProjectRequest;
import com.shuklaji.apiaura.project.service.ProjectService;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import com.shuklaji.apiaura.user.service.UserResponseMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceImplTest {

    private static final Instant FIXED_NOW = Instant.parse("2026-12-11T12:00:00Z");

    @Mock
    private UserRepository userRepository;
    @Mock
    private RefreshTokenRepository refreshTokenRepository;
    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private UserResponseMapper userResponseMapper;
    @Mock
    private OrganizationService organizationService;
    @Mock
    private ProjectService projectService;
    @Mock
    private AuthEmailService authEmailService;

    private JwtProperties jwtProperties;
    private InMemoryTokenRevocationStore revocationStore;
    private JwtService jwtService;
    private AuthTokenCrypto authTokenCrypto;
    private AuthServiceImpl authService;

    @BeforeEach
    void setUp() {
        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        jwtProperties = new JwtProperties();
        jwtProperties.setSecret("0123456789abcdef0123456789abcdef0123456789abcdef");
        jwtProperties.setAccessTokenExpiration(900_000L);
        jwtProperties.setRefreshTokenExpiration(604_800_000L);
        jwtProperties.validateSecretStrength();

        revocationStore = new InMemoryTokenRevocationStore(fixedClock);
        jwtService = new JwtService(jwtProperties, revocationStore, fixedClock);
        authTokenCrypto = new AuthTokenCrypto();

        authService = new AuthServiceImpl(
                userRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                passwordEncoder,
                authenticationManager,
                jwtService,
                jwtProperties,
                revocationStore,
                userResponseMapper,
                organizationService,
                projectService,
                authTokenCrypto,
                authEmailService,
                fixedClock
        );
    }

    @Test
    void shouldRegisterUserPersistHashedRefreshTokenAndReturnSession() {
        UUID userId = UUID.randomUUID();
        RegisterRequest req = new RegisterRequest();
        req.setName("Dev User");
        req.setEmail("DEV@APIAURA.TEST");
        req.setPassword("Password123!");
        req.setMobileNumber("+919876543210");

        when(userRepository.existsByEmailIgnoreCase("dev@apiaura.test")).thenReturn(false);
        when(passwordEncoder.encode("Password123!")).thenReturn("$2a$hashed");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            u.setId(userId);
            return u;
        });
        when(userResponseMapper.toResponse(any(User.class), eq(null))).thenReturn(
                UserResponse.builder()
                        .id(userId)
                        .name("Dev User")
                        .email("dev@apiaura.test")
                        .status(UserStatus.ACTIVE)
                        .build()
        );

        UUID orgId = UUID.randomUUID();
        when(organizationService.create(eq(userId), any(CreateOrganizationRequest.class)))
                .thenReturn(OrganizationResponse.builder().id(orgId).name("Dev User's Organization").build());

        AuthResponse response = authService.register(req);

        assertThat(response.getAccessToken()).isNotBlank();
        assertThat(response.getRefreshToken()).isNotBlank();
        assertThat(response.getExpiresIn()).isEqualTo(900L);
        assertThat(response.getUser().getEmail()).isEqualTo("dev@apiaura.test");
        assertThat(jwtService.extractUserId(response.getAccessToken())).isEqualTo(userId);

        ArgumentCaptor<CreateOrganizationRequest> orgCaptor = ArgumentCaptor.forClass(CreateOrganizationRequest.class);
        verify(organizationService).create(eq(userId), orgCaptor.capture());
        assertThat(orgCaptor.getValue().getName()).isEqualTo("Dev User's Organization");
        assertThat(orgCaptor.getValue().getSlug()).startsWith("dev-user-");

        ArgumentCaptor<CreateProjectRequest> projectCaptor = ArgumentCaptor.forClass(CreateProjectRequest.class);
        verify(projectService).create(eq(userId), projectCaptor.capture());
        assertThat(projectCaptor.getValue().getName()).isEqualTo("Dev User's Default Project");
        assertThat(projectCaptor.getValue().getOrganizationId()).isEqualTo(orgId);

        ArgumentCaptor<RefreshToken> tokenCaptor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(refreshTokenRepository).save(tokenCaptor.capture());
        RefreshToken stored = tokenCaptor.getValue();
        assertThat(stored.getTokenHash()).isEqualTo(authTokenCrypto.sha256Base64(response.getRefreshToken()));
        assertThat(stored.getExpiresAt()).isEqualTo(FIXED_NOW.plusMillis(604_800_000L));
        assertThat(stored.getRevokedAt()).isNull();
    }

    @Test
    void shouldRejectDuplicateRegistrationEmail() {
        RegisterRequest req = new RegisterRequest();
        req.setName("Dev");
        req.setEmail("dev@apiaura.test");
        req.setPassword("Password123!");

        when(userRepository.existsByEmailIgnoreCase("dev@apiaura.test")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(req))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("already registered");
    }

    @Test
    void shouldLoginPruneExpiredTokensAndIssueSession() {
        UUID userId = UUID.randomUUID();
        User user = createActiveUser(userId, "user@apiaura.test");

        LoginRequest req = new LoginRequest();
        req.setEmail("USER@APIAURA.TEST");
        req.setPassword("Password123!");

        when(userRepository.findByEmailIgnoreCase("user@apiaura.test")).thenReturn(Optional.of(user));
        when(userRepository.save(user)).thenReturn(user);
        when(userResponseMapper.toResponse(user, null)).thenReturn(
                UserResponse.builder().id(userId).email("user@apiaura.test").build()
        );

        AuthResponse response = authService.login(req);

        verify(authenticationManager).authenticate(any(UsernamePasswordAuthenticationToken.class));
        verify(refreshTokenRepository).deleteByUserIdAndExpiresAtBefore(userId, FIXED_NOW);
        verify(refreshTokenRepository).save(any(RefreshToken.class));
        assertThat(user.getLastLoginAt()).isEqualTo(FIXED_NOW);
        assertThat(response.getAccessToken()).isNotBlank();
    }

    @Test
    void shouldThrowUnauthorizedOnInvalidLoginCredentials() {
        LoginRequest req = new LoginRequest();
        req.setEmail("user@apiaura.test");
        req.setPassword("wrong");

        when(authenticationManager.authenticate(any()))
                .thenThrow(new BadCredentialsException("Bad credentials"));

        assertThatThrownBy(() -> authService.login(req))
                .isInstanceOf(UnauthorizedException.class);
    }

    @Test
    void shouldRotateValidRefreshTokenAndAllowAutoLogin() {
        UUID userId = UUID.randomUUID();
        User user = createActiveUser(userId, "user@apiaura.test");

        String rawToken = "valid-refresh-token";
        RefreshToken existing = new RefreshToken();
        existing.setUser(user);
        existing.setTokenHash(authTokenCrypto.sha256Base64(rawToken));
        existing.setExpiresAt(FIXED_NOW.plusSeconds(3600));

        when(refreshTokenRepository.findByTokenHashWithUser(existing.getTokenHash()))
                .thenReturn(Optional.of(existing));
        when(userResponseMapper.toResponse(user, null)).thenReturn(
                UserResponse.builder().id(userId).email("user@apiaura.test").build()
        );

        AuthResponse refreshed = authService.refresh(rawToken);

        assertThat(existing.getRevokedAt()).isEqualTo(FIXED_NOW);
        verify(refreshTokenRepository).deleteByUserIdAndExpiresAtBefore(userId, FIXED_NOW);
        assertThat(refreshed.getRefreshToken()).isNotEqualTo(rawToken);
        assertThat(jwtService.extractUserId(refreshed.getAccessToken())).isEqualTo(userId);
    }

    @Test
    void shouldDeleteExpiredRefreshTokenFromDbAndRejectRefresh() {
        UUID userId = UUID.randomUUID();
        User user = createActiveUser(userId, "user@apiaura.test");

        String rawToken = "expired-refresh-token";
        RefreshToken expired = new RefreshToken();
        expired.setUser(user);
        expired.setTokenHash(authTokenCrypto.sha256Base64(rawToken));
        expired.setExpiresAt(FIXED_NOW.minusSeconds(10));

        when(refreshTokenRepository.findByTokenHashWithUser(expired.getTokenHash()))
                .thenReturn(Optional.of(expired));

        assertThatThrownBy(() -> authService.refresh(rawToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("expired");

        verify(refreshTokenRepository).delete(expired);
    }

    @Test
    void shouldRevokeAllSessionsWhenRevokedRefreshTokenIsReused() {
        UUID userId = UUID.randomUUID();
        User user = createActiveUser(userId, "user@apiaura.test");

        String rawToken = "reused-token";
        RefreshToken revoked = new RefreshToken();
        revoked.setUser(user);
        revoked.setTokenHash(authTokenCrypto.sha256Base64(rawToken));
        revoked.setExpiresAt(FIXED_NOW.plusSeconds(3600));
        revoked.setRevokedAt(FIXED_NOW.minusSeconds(60));

        String existingAccessToken = jwtService.generateAccessToken(userId);
        JwtClaimsPayload accessClaims = jwtService.parseAndValidateAccessToken(existingAccessToken);

        when(refreshTokenRepository.findByTokenHashWithUser(revoked.getTokenHash()))
                .thenReturn(Optional.of(revoked));

        assertThatThrownBy(() -> authService.refresh(rawToken))
                .isInstanceOf(UnauthorizedException.class)
                .hasMessageContaining("revoked");

        verify(refreshTokenRepository).deleteByUserId(userId);
        assertThat(revocationStore.isRevoked(accessClaims.tokenId(), userId, accessClaims.issuedAt())).isTrue();
    }

    @Test
    void shouldDeleteRefreshTokenAndRevokeAccessTokenOnLogout() {
        UUID userId = UUID.randomUUID();
        String rawRefresh = "logout-refresh";
        RefreshToken entity = new RefreshToken();
        entity.setTokenHash(authTokenCrypto.sha256Base64(rawRefresh));
        String accessToken = jwtService.generateAccessToken(userId);
        JwtClaimsPayload claims = jwtService.parseAndValidateAccessToken(accessToken);

        when(refreshTokenRepository.findByTokenHash(entity.getTokenHash()))
                .thenReturn(Optional.of(entity));

        authService.logout(rawRefresh, accessToken);

        verify(refreshTokenRepository).delete(entity);
        assertThat(revocationStore.isRevoked(claims.tokenId(), userId, claims.issuedAt())).isTrue();
    }

    @Test
    void shouldGenerateAndConsumePasswordResetTokenAndRevokeSessions() {
        UUID userId = UUID.randomUUID();
        User user = createActiveUser(userId, "user@apiaura.test");

        when(userRepository.findByEmailIgnoreCase("user@apiaura.test")).thenReturn(Optional.of(user));
        when(passwordResetTokenRepository.findAllByUserIdAndUsedAtIsNull(userId)).thenReturn(List.of());

        ForgotPasswordRequest forgotReq = new ForgotPasswordRequest();
        forgotReq.setEmail("user@apiaura.test");
        authService.forgotPassword(forgotReq);

        ArgumentCaptor<PasswordResetToken> captor = ArgumentCaptor.forClass(PasswordResetToken.class);
        verify(passwordResetTokenRepository).save(captor.capture());
        verify(authEmailService).sendPasswordResetEmail(eq("user@apiaura.test"), eq("User"), any(), any());

        PasswordResetToken savedReset = captor.getValue();
        String rawResetToken = "raw-reset-token";
        savedReset.setTokenHash(authTokenCrypto.sha256Base64(rawResetToken));

        when(passwordResetTokenRepository.findByTokenHashWithUser(savedReset.getTokenHash()))
                .thenReturn(Optional.of(savedReset));
        when(passwordEncoder.encode("NewStrongPass123!")).thenReturn("new-hash");

        ResetPasswordRequest resetReq = new ResetPasswordRequest();
        resetReq.setToken(rawResetToken);
        resetReq.setNewPassword("NewStrongPass123!");
        authService.resetPassword(resetReq);

        assertThat(user.getPasswordHash()).isEqualTo("new-hash");
        assertThat(savedReset.getUsedAt()).isEqualTo(FIXED_NOW);
        verify(refreshTokenRepository).deleteByUserId(userId);
    }

    private User createActiveUser(UUID userId, String email) {
        User user = new User();
        user.setId(userId);
        user.setName("User");
        user.setEmail(email);
        user.setPasswordHash("$2a$encoded");
        user.setStatus(UserStatus.ACTIVE);
        return user;
    }
}
