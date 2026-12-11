package com.shuklaji.apiaura.auth.service;

import com.shuklaji.apiaura.auth.repository.PasswordResetTokenRepository;
import com.shuklaji.apiaura.auth.repository.RefreshTokenRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefreshTokenCleanupTaskTest {

    @Mock
    private RefreshTokenRepository refreshTokenRepository;

    @Mock
    private PasswordResetTokenRepository passwordResetTokenRepository;

    @InjectMocks
    private RefreshTokenCleanupTask cleanupTask;

    @Test
    void shouldPurgeExpiredRefreshAndPasswordResetTokens() {
        when(refreshTokenRepository.deleteByExpiresAtBefore(any(Instant.class))).thenReturn(3L);
        when(passwordResetTokenRepository.deleteByExpiresAtBefore(any(Instant.class))).thenReturn(1L);

        cleanupTask.purgeExpiredTokens();

        verify(refreshTokenRepository).deleteByExpiresAtBefore(any(Instant.class));
        verify(passwordResetTokenRepository).deleteByExpiresAtBefore(any(Instant.class));
    }
}
