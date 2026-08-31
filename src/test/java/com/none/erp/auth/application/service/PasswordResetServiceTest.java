package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.PasswordManagementDto.ForgotPasswordRequest;
import com.none.erp.auth.application.dto.PasswordManagementDto.ResetPasswordRequest;
import com.none.erp.auth.domain.model.PasswordResetToken;
import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.PasswordResetTokenRepository;
import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.communication.application.service.EmailNotificationService;
import com.none.erp.communication.application.service.SmsNotificationService;
import com.none.erp.communication.infrastructure.config.SesEmailProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PasswordResetServiceTest {
    @Mock private UserRepository userRepository;
    @Mock private PasswordResetTokenRepository tokenRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private EmailNotificationService emailNotificationService;
    @Mock private SmsNotificationService smsNotificationService;
    @Mock private RefreshTokenRepository refreshTokenRepository;

    private PasswordResetService service;
    private final SesEmailProperties properties = new SesEmailProperties();

    @BeforeEach
    void setUp() {
        service = new PasswordResetService(userRepository, tokenRepository, passwordEncoder,
                emailNotificationService, smsNotificationService, refreshTokenRepository, properties);
    }

    @Test
    void forgotPasswordReturnsSameMessageForUnknownEmail() {
        when(userRepository.findByEmail("unknown@example.com")).thenReturn(Optional.empty());

        String message = service.requestReset(new ForgotPasswordRequest(" unknown@example.com "));

        assertThat(message).contains("If an account exists");
        verifyNoInteractions(tokenRepository, emailNotificationService);
    }

    @Test
    void forgotPasswordSilentlyThrottlesAfterFiveRequestsPerHour() {
        User user = user(7L, true);
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(tokenRepository.countCreatedSince(eq(7L), any())).thenReturn(5L);

        String message = service.requestReset(new ForgotPasswordRequest("user@example.com"));

        assertThat(message).contains("If an account exists");
        verify(tokenRepository, never()).create(any(), any(), any(), any());
        verify(tokenRepository, never()).invalidateActiveForUser(any(), any());
        verifyNoInteractions(emailNotificationService);
    }

    @Test
    void forgotPasswordStoresHashAndQueuesEmailForActiveUser() {
        User user = user(7L, true);
        when(userRepository.findByEmail("user@example.com")).thenReturn(Optional.of(user));
        when(tokenRepository.create(any(), any(), any(), any())).thenAnswer(invocation -> {
            PasswordResetToken token = PasswordResetToken.create(
                    invocation.getArgument(0, Long.class), invocation.getArgument(1, String.class),
                    invocation.getArgument(2, OffsetDateTime.class), false,
                    invocation.getArgument(3, OffsetDateTime.class));
            token.setId(11L);
            return token;
        });

        service.requestReset(new ForgotPasswordRequest("user@example.com"));

        ArgumentCaptor<String> rawToken = ArgumentCaptor.forClass(String.class);
        verify(emailNotificationService).enqueuePasswordReset(eq(42L), eq(7L), eq("user@example.com"), eq("user"), rawToken.capture());
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(tokenRepository).create(eq(7L), hash.capture(), any(), any());
        assertThat(rawToken.getValue()).isNotBlank();
        assertThat(hash.getValue()).hasSize(64).isNotEqualTo(rawToken.getValue());
        verify(tokenRepository).invalidateActiveForUser(eq(7L), any());
        verify(smsNotificationService).enqueueSecurityNotification(eq(42L), eq(7L), eq("+15555555555"),
                eq(com.none.erp.communication.domain.model.CommunicationModels.NotificationType.PASSWORD_RESET_REQUESTED), eq(Map.of()));
    }

    @Test
    void resetPasswordConsumesTokenUpdatesPasswordAndRevokesSessions() {
        User user = user(7L, true);
        PasswordResetToken token = PasswordResetToken.create(
                7L, "hash", OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(10), false,
                OffsetDateTime.now(ZoneOffset.UTC));
        token.setId(11L);
        when(tokenRepository.findByTokenHashAndUsedFalse(any())).thenReturn(Optional.of(token));
        when(tokenRepository.consumeIfValid(eq(11L), any())).thenReturn(true);
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(passwordEncoder.encode("new-password")).thenReturn("encoded-password");

        service.resetPassword(new ResetPasswordRequest("raw-token", "new-password"));

        verify(userRepository).save(argThat(saved -> saved.getPasswordHash().equals("encoded-password")));
        verify(tokenRepository).consumeIfValid(eq(11L), any());
        verify(refreshTokenRepository).revokeAllForUser(7L);
    }

    @Test
    void resetPasswordRejectsAlreadyConsumedOrUnknownToken() {
        when(tokenRepository.findByTokenHashAndUsedFalse(any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.resetPassword(new ResetPasswordRequest("bad-token", "new-password")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Invalid or expired password reset token");
        verifyNoInteractions(userRepository, passwordEncoder, refreshTokenRepository);
    }

    private User user(Long id, boolean active) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new User(id, 42L, "user", "old-hash", "User", active,
                now, now, "user@example.com", "+15555555555");
    }
}
