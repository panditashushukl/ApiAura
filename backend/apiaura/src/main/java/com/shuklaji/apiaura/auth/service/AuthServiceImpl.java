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
import com.shuklaji.apiaura.common.security.JwtClaimsPayload;
import com.shuklaji.apiaura.common.security.JwtService;
import com.shuklaji.apiaura.common.security.JwtValidationException;
import com.shuklaji.apiaura.common.security.TokenRevocationValidator;
import com.shuklaji.apiaura.organization.dto.request.CreateOrganizationRequest;
import com.shuklaji.apiaura.organization.dto.response.OrganizationResponse;
import com.shuklaji.apiaura.organization.service.OrganizationService;
import com.shuklaji.apiaura.project.dto.request.CreateProjectRequest;
import com.shuklaji.apiaura.project.service.ProjectService;
import com.shuklaji.apiaura.user.dto.response.UserResponse;
import com.shuklaji.apiaura.user.entity.User;
import com.shuklaji.apiaura.user.repository.UserRepository;
import com.shuklaji.apiaura.user.service.UserResponseMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Slf4j
@Service
public class AuthServiceImpl implements AuthService {

    private static final Duration PASSWORD_RESET_TTL = Duration.ofHours(1);

    private final UserRepository userRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;
    private final JwtProperties jwtProperties;
    private final TokenRevocationValidator tokenRevocationValidator;
    private final UserResponseMapper userResponseMapper;
    private final OrganizationService organizationService;
    private final ProjectService projectService;
    private final AuthTokenCrypto authTokenCrypto;
    private final AuthEmailService authEmailService;
    private final Clock clock;

    @Value("${app.frontend.url:http://localhost:4200}")
    private String frontendBaseUrl = "http://localhost:4200";

    @Autowired
    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            JwtProperties jwtProperties,
            TokenRevocationValidator tokenRevocationValidator,
            UserResponseMapper userResponseMapper,
            OrganizationService organizationService,
            ProjectService projectService,
            AuthTokenCrypto authTokenCrypto,
            AuthEmailService authEmailService
    ) {
        this(
                userRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                passwordEncoder,
                authenticationManager,
                jwtService,
                jwtProperties,
                tokenRevocationValidator,
                userResponseMapper,
                organizationService,
                projectService,
                authTokenCrypto,
                authEmailService,
                Clock.systemUTC()
        );
    }

    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            JwtProperties jwtProperties,
            TokenRevocationValidator tokenRevocationValidator,
            UserResponseMapper userResponseMapper,
            OrganizationService organizationService,
            AuthTokenCrypto authTokenCrypto,
            AuthEmailService authEmailService,
            Clock clock
    ) {
        this(
                userRepository,
                refreshTokenRepository,
                passwordResetTokenRepository,
                passwordEncoder,
                authenticationManager,
                jwtService,
                jwtProperties,
                tokenRevocationValidator,
                userResponseMapper,
                organizationService,
                null,
                authTokenCrypto,
                authEmailService,
                clock
        );
    }

    public AuthServiceImpl(
            UserRepository userRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            AuthenticationManager authenticationManager,
            JwtService jwtService,
            JwtProperties jwtProperties,
            TokenRevocationValidator tokenRevocationValidator,
            UserResponseMapper userResponseMapper,
            OrganizationService organizationService,
            ProjectService projectService,
            AuthTokenCrypto authTokenCrypto,
            AuthEmailService authEmailService,
            Clock clock
    ) {
        this.userRepository = userRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
        this.jwtProperties = jwtProperties;
        this.tokenRevocationValidator = tokenRevocationValidator;
        this.userResponseMapper = userResponseMapper;
        this.organizationService = organizationService;
        this.projectService = projectService;
        this.authTokenCrypto = authTokenCrypto;
        this.authEmailService = authEmailService;
        this.clock = clock;
    }

    @Override
    @Transactional
    public AuthResponse register(RegisterRequest request) {
        String email = normalizeEmail(request.getEmail());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new BadRequestException("Email is already registered");
        }

        Instant now = clock.instant();

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(email);
        user.setMobileNumber(trimToNull(request.getMobileNumber()));
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setStatus(UserStatus.ACTIVE);
        user.setLastLoginAt(now);
        user = userRepository.save(user);

        CreateOrganizationRequest orgRequest = new CreateOrganizationRequest();
        if (StringUtils.hasText(request.getOrganizationName())) {
            orgRequest.setName(request.getOrganizationName().trim());
            orgRequest.setSlug(resolveSlug(request.getOrganizationSlug(), request.getOrganizationName()));
        } else {
            String defaultOrgName = user.getName() + "'s Organization";
            orgRequest.setName(defaultOrgName);
            orgRequest.setSlug(resolveUserScopedSlug(user.getName(), user.getId()));
        }
        OrganizationResponse createdOrg = organizationService.create(user.getId(), orgRequest);

        if (projectService != null) {
            CreateProjectRequest projectRequest = new CreateProjectRequest();
            projectRequest.setName(user.getName() + "'s Default Project");
            projectRequest.setDescription("Default API workspace project");
            if (createdOrg != null) {
                projectRequest.setOrganizationId(createdOrg.getId());
            }
            projectService.create(user.getId(), projectRequest);
        }

        return issueSession(user);
    }

    @Override
    @Transactional
    public AuthResponse login(LoginRequest request) {
        String email = normalizeEmail(request.getEmail());

        try {
            authenticationManager.authenticate(
                    new UsernamePasswordAuthenticationToken(email, request.getPassword())
            );
        } catch (DisabledException | LockedException ex) {
            throw new UnauthorizedException("User account is not active");
        } catch (AuthenticationException ex) {
            throw new UnauthorizedException("Invalid email or password. Please enter valid credentials.");
        }

        User user = userRepository.findByEmailIgnoreCase(email)
                .orElseThrow(() -> new UnauthorizedException(
                        "Invalid email or password. Please enter valid credentials."
                ));

        if (user.getStatus() != UserStatus.ACTIVE) {
            throw new UnauthorizedException("User account is not active");
        }

        Instant now = clock.instant();
        user.setLastLoginAt(now);
        user = userRepository.save(user);

        // Prune already-expired refresh tokens for this user on login
        refreshTokenRepository.deleteByUserIdAndExpiresAtBefore(user.getId(), now);

        return issueSession(user);
    }

    @Override
    @Transactional(noRollbackFor = UnauthorizedException.class)
    public AuthResponse refresh(String rawRefreshToken) {
        if (!StringUtils.hasText(rawRefreshToken)) {
            throw new UnauthorizedException("Refresh token is required");
        }

        Instant now = clock.instant();
        String tokenHash = authTokenCrypto.sha256Base64(rawRefreshToken.trim());

        RefreshToken refreshToken = refreshTokenRepository.findByTokenHashWithUser(tokenHash)
                .orElseThrow(() -> new UnauthorizedException("Invalid refresh token"));

        User user = refreshToken.getUser();

        if (refreshToken.isExpired(now)) {
            refreshTokenRepository.delete(refreshToken);
            throw new UnauthorizedException("Refresh token has expired");
        }

        if (refreshToken.isRevoked()) {
            // Token reuse detected: revoke all active sessions for the account
            revokeAllSessionsForUser(user.getId(), now);
            throw new UnauthorizedException("Refresh token has been revoked");
        }

        if (user.getStatus() != UserStatus.ACTIVE) {
            refreshTokenRepository.delete(refreshToken);
            throw new UnauthorizedException("User account is not active");
        }

        // Rotate refresh token: revoke the consumed token and prune any expired tokens for this user
        refreshToken.setRevokedAt(now);
        refreshTokenRepository.save(refreshToken);
        refreshTokenRepository.deleteByUserIdAndExpiresAtBefore(user.getId(), now);

        return issueSession(user);
    }

    @Override
    @Transactional
    public void logout(String rawRefreshToken, String rawAccessToken) {
        if (StringUtils.hasText(rawRefreshToken)) {
            String tokenHash = authTokenCrypto.sha256Base64(rawRefreshToken.trim());
            refreshTokenRepository.findByTokenHash(tokenHash)
                    .ifPresent(refreshTokenRepository::delete);
        }

        if (StringUtils.hasText(rawAccessToken)) {
            try {
                JwtClaimsPayload claims = jwtService.parseAndValidateAccessToken(rawAccessToken);
                tokenRevocationValidator.revokeToken(claims.tokenId(), claims.expiresAt());
            } catch (JwtValidationException ignored) {
                // Access token is already expired or invalid; no jti revocation needed
            }
        }
    }

    @Override
    @Transactional
    public void logoutAll(UUID userId, String rawRefreshToken) {
        UUID resolvedUserId = userId;
        if (resolvedUserId == null && StringUtils.hasText(rawRefreshToken)) {
            String tokenHash = authTokenCrypto.sha256Base64(rawRefreshToken.trim());
            resolvedUserId = refreshTokenRepository.findByTokenHashWithUser(tokenHash)
                    .map(rt -> rt.getUser().getId())
                    .orElse(null);
        }

        if (resolvedUserId != null) {
            revokeAllSessionsForUser(resolvedUserId, clock.instant());
        }
    }

    @Override
    @Transactional
    public AuthResponse issueSession(User user) {
        UserResponse userResponse = userResponseMapper.toResponse(user, null);
        String accessToken = jwtService.generateAccessToken(
                user.getId(),
                userResponse.getOrganizationId()
        );

        String rawRefreshToken = authTokenCrypto.generateOpaqueToken();
        Instant now = clock.instant();

        RefreshToken entity = new RefreshToken();
        entity.setUser(user);
        entity.setTokenHash(authTokenCrypto.sha256Base64(rawRefreshToken));
        entity.setExpiresAt(now.plusMillis(jwtProperties.getRefreshTokenExpiration()));
        refreshTokenRepository.save(entity);

        return AuthResponse.builder()
                .accessToken(accessToken)
                .refreshToken(rawRefreshToken)
                .expiresIn(jwtProperties.getAccessTokenExpiration() / 1000L)
                .user(userResponse)
                .build();
    }

    @Override
    @Transactional
    public void forgotPassword(ForgotPasswordRequest request) {
        String email = normalizeEmail(request.getEmail());
        userRepository.findByEmailIgnoreCase(email).ifPresent(user -> {
            Instant now = clock.instant();
            List<PasswordResetToken> activeTokens =
                    passwordResetTokenRepository.findAllByUserIdAndUsedAtIsNull(user.getId());
            for (PasswordResetToken token : activeTokens) {
                token.setUsedAt(now);
            }
            if (!activeTokens.isEmpty()) {
                passwordResetTokenRepository.saveAll(activeTokens);
            }

            String rawToken = authTokenCrypto.generateOpaqueToken();
            Instant expiresAt = now.plus(PASSWORD_RESET_TTL);

            PasswordResetToken resetToken = new PasswordResetToken();
            resetToken.setUser(user);
            resetToken.setTokenHash(authTokenCrypto.sha256Base64(rawToken));
            resetToken.setExpiresAt(expiresAt);
            passwordResetTokenRepository.save(resetToken);

            String baseUrl = frontendBaseUrl != null && frontendBaseUrl.endsWith("/")
                    ? frontendBaseUrl.substring(0, frontendBaseUrl.length() - 1)
                    : (frontendBaseUrl != null ? frontendBaseUrl : "http://localhost:4200");
            String resetUrl = baseUrl + "/reset-password?token=" + rawToken;

            authEmailService.sendPasswordResetEmail(user.getEmail(), user.getName(), resetUrl, expiresAt);
            log.info("Password reset token generated for user {}", user.getEmail());
        });
    }

    @Override
    @Transactional
    public void resetPassword(ResetPasswordRequest request) {
        Instant now = clock.instant();
        String tokenHash = authTokenCrypto.sha256Base64(request.getToken().trim());

        PasswordResetToken resetToken = passwordResetTokenRepository.findByTokenHashWithUser(tokenHash)
                .orElseThrow(() -> new BadRequestException("Invalid or expired password reset link"));

        if (resetToken.isUsed() || resetToken.isExpired(now)) {
            throw new BadRequestException(
                    "This password reset link has already been used or has expired. Please request a new one."
            );
        }

        User user = resetToken.getUser();
        user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        userRepository.save(user);

        resetToken.setUsedAt(now);
        passwordResetTokenRepository.save(resetToken);

        revokeAllSessionsForUser(user.getId(), now);
        log.info("Password reset completed and active sessions revoked for user {}", user.getEmail());
    }

    private void revokeAllSessionsForUser(UUID userId, Instant now) {
        refreshTokenRepository.deleteByUserId(userId);
        tokenRevocationValidator.revokeAllUserTokens(userId, now);
    }

    private String resolveSlug(String explicitSlug, String organizationName) {
        if (StringUtils.hasText(explicitSlug)) {
            return explicitSlug.trim().toLowerCase(Locale.ROOT);
        }
        String sanitized = organizationName.trim()
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("(^-+|-+$)", "");
        if (sanitized.length() < 2) {
            sanitized = "org-" + UUID.randomUUID().toString().substring(0, 8);
        }
        return sanitized;
    }

    private String resolveUserScopedSlug(String userName, UUID userId) {
        String base = resolveSlug(null, userName);
        String suffix = userId != null ? userId.toString().substring(0, 8) : UUID.randomUUID().toString().substring(0, 8);
        return base + "-" + suffix;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
