package com.shuklaji.apiaura.auth.service;

import com.shuklaji.apiaura.auth.repository.PasswordResetTokenRepository;
import com.shuklaji.apiaura.auth.repository.RefreshTokenRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

/**
 * Periodically removes expired refresh tokens and password reset tokens from PostgreSQL
 * so expired credentials do not accumulate in the database.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RefreshTokenCleanupTask {

    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final Clock clock = Clock.systemUTC();

    @Scheduled(fixedDelayString = "${security.jwt.refresh-token-cleanup-interval-ms:3600000}")
    @Transactional
    public void purgeExpiredTokens() {
        Instant now = clock.instant();
        long deletedRefreshTokens = refreshTokenRepository.deleteByExpiresAtBefore(now);
        long deletedResetTokens = passwordResetTokenRepository.deleteByExpiresAtBefore(now);

        if (deletedRefreshTokens > 0 || deletedResetTokens > 0) {
            log.info("Purged {} expired refresh token(s) and {} expired password reset token(s)",
                    deletedRefreshTokens, deletedResetTokens);
        }
    }
}
