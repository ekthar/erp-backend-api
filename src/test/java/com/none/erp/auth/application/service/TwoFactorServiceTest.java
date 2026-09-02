package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.LoginChallengeResponse;
import com.none.erp.auth.application.dto.TwoFactorDto.TwoFactorStatusResponse;
import com.none.erp.auth.domain.model.TwoFactorChallenge;
import com.none.erp.auth.domain.model.TwoFactorSettings;
import com.none.erp.auth.domain.model.TwoFactorSettings.DeliveryChannel;
import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.TwoFactorChallengeRepository;
import com.none.erp.auth.domain.repository.TwoFactorSettingsRepository;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.communication.application.service.EmailNotificationService;
import com.none.erp.communication.application.service.SmsNotificationService;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.communication.infrastructure.crypto.TokenHasher;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TwoFactorServiceTest {

    @Mock private TwoFactorSettingsRepository settingsRepository;
    @Mock private TwoFactorChallengeRepository challengeRepository;
    @Mock private UserRepository userRepository;
    @Mock private EmailNotificationService emailNotificationService;
    @Mock private SmsNotificationService smsNotificationService;
    @Mock private AuditLogWriter auditLogWriter;
    @Mock private PasswordEncoder passwordEncoder;

    private final OtpCodeService otpCodeService = new OtpCodeService();
    private TwoFactorService service;

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    @BeforeEach
    void setUp() {
        service = new TwoFactorService(settingsRepository, challengeRepository, userRepository,
                otpCodeService, emailNotificationService, smsNotificationService, auditLogWriter,
                passwordEncoder);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    // ---- isEnabled -------------------------------------------------------

    @Test
    void isEnabledReturnsFalseWhenNoSettings() {
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID)).thenReturn(Optional.empty());
        assertThat(service.isEnabled(USER_ID, ORG_ID)).isFalse();
    }

    @Test
    void isEnabledReflectsStoredFlag() {
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID))
                .thenReturn(Optional.of(enabledSettings(DeliveryChannel.EMAIL)));
        assertThat(service.isEnabled(USER_ID, ORG_ID)).isTrue();
    }

    // ---- enable self -----------------------------------------------------

    @Test
    void enableForCurrentUserPersistsEnabledSettingsAndAudits() {
        CurrentUserContext.set(USER_ID, ORG_ID);
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID)).thenReturn(Optional.empty());
        when(settingsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TwoFactorStatusResponse status = service.enableForCurrentUser(DeliveryChannel.SMS);

        assertThat(status.enabled()).isTrue();
        assertThat(status.deliveryChannel()).isEqualTo("SMS");
        ArgumentCaptor<TwoFactorSettings> captor = ArgumentCaptor.forClass(TwoFactorSettings.class);
        verify(settingsRepository).save(captor.capture());
        assertThat(captor.getValue().isEnabled()).isTrue();
        assertThat(captor.getValue().getDeliveryChannel()).isEqualTo(DeliveryChannel.SMS);
        verify(auditLogWriter).write(eq(ORG_ID), eq(USER_ID), eq("TWO_FACTOR_SETTINGS"), eq(USER_ID),
                eq("TWO_FACTOR_ENABLED"), anyString(), anyString());
    }

    @Test
    void enableForCurrentUserDefaultsToEmailWhenChannelNull() {
        CurrentUserContext.set(USER_ID, ORG_ID);
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID)).thenReturn(Optional.empty());
        when(settingsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TwoFactorStatusResponse status = service.enableForCurrentUser(null);

        assertThat(status.deliveryChannel()).isEqualTo("EMAIL");
    }

    @Test
    void enableForCurrentUserThrowsWhenNoUserInContext() {
        assertThatThrownBy(() -> service.enableForCurrentUser(DeliveryChannel.EMAIL))
                .isInstanceOf(IllegalStateException.class);
    }

    // ---- disable self ----------------------------------------------------

    @Test
    void disableForCurrentUserDisablesRevokesChallengesAndAudits() {
        CurrentUserContext.set(USER_ID, ORG_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(USER_ID, ORG_ID, true)));
        when(passwordEncoder.matches("password", "hash")).thenReturn(true);
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID))
                .thenReturn(Optional.of(enabledSettings(DeliveryChannel.EMAIL)));
        when(settingsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TwoFactorStatusResponse status = service.disableForCurrentUser("password");

        assertThat(status.enabled()).isFalse();
        verify(challengeRepository).consumePendingForUser(eq(USER_ID), eq(ORG_ID), any());
        verify(auditLogWriter).write(eq(ORG_ID), eq(USER_ID), eq("TWO_FACTOR_SETTINGS"), eq(USER_ID),
                eq("TWO_FACTOR_DISABLED"), anyString(), anyString());
    }

    @Test
    void disableForCurrentUserRejectsWrongPasswordAndDoesNotDisable() {
        CurrentUserContext.set(USER_ID, ORG_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(USER_ID, ORG_ID, true)));
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);

        assertThatThrownBy(() -> service.disableForCurrentUser("wrong"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Password confirmation is required");

        verify(settingsRepository, never()).save(any());
        verify(challengeRepository, never()).consumePendingForUser(anyLong(), anyLong(), any());
    }

    @Test
    void disableForCurrentUserRejectsMissingPasswordWithoutEncoding() {
        CurrentUserContext.set(USER_ID, ORG_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user(USER_ID, ORG_ID, true)));

        assertThatThrownBy(() -> service.disableForCurrentUser(null))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.disableForCurrentUser("  "))
                .isInstanceOf(IllegalArgumentException.class);

        verify(passwordEncoder, never()).matches(anyString(), anyString());
        verify(settingsRepository, never()).save(any());
    }

    // ---- admin force -----------------------------------------------------

    @Test
    void adminSetTwoFactorEnablesTargetWithinOrganization() {
        CurrentUserContext.set(99L, ORG_ID);
        User target = user(USER_ID, ORG_ID, true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(target));
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID)).thenReturn(Optional.empty());
        when(settingsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TwoFactorStatusResponse status = service.adminSetTwoFactor(USER_ID, true);

        assertThat(status.enabled()).isTrue();
        verify(auditLogWriter).write(eq(ORG_ID), eq(99L), eq("TWO_FACTOR_SETTINGS"), eq(USER_ID),
                eq("TWO_FACTOR_ADMIN_ENABLED"), anyString(), anyString());
        verify(challengeRepository, never()).consumePendingForUser(anyLong(), anyLong(), any());
    }

    @Test
    void adminSetTwoFactorDisableRevokesPendingChallenges() {
        CurrentUserContext.set(99L, ORG_ID);
        User target = user(USER_ID, ORG_ID, true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(target));
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID))
                .thenReturn(Optional.of(enabledSettings(DeliveryChannel.EMAIL)));
        when(settingsRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        TwoFactorStatusResponse status = service.adminSetTwoFactor(USER_ID, false);

        assertThat(status.enabled()).isFalse();
        verify(challengeRepository).consumePendingForUser(eq(USER_ID), eq(ORG_ID), any());
        verify(auditLogWriter).write(eq(ORG_ID), eq(99L), eq("TWO_FACTOR_SETTINGS"), eq(USER_ID),
                eq("TWO_FACTOR_ADMIN_DISABLED"), anyString(), anyString());
    }

    @Test
    void adminSetTwoFactorRejectsTargetInAnotherOrganization() {
        CurrentUserContext.set(99L, ORG_ID);
        User target = user(USER_ID, 777L, true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(target));

        assertThatThrownBy(() -> service.adminSetTwoFactor(USER_ID, true))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");
        verify(settingsRepository, never()).save(any());
    }

    @Test
    void adminSetTwoFactorRejectsUnknownTarget() {
        CurrentUserContext.set(99L, ORG_ID);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.adminSetTwoFactor(USER_ID, true))
                .isInstanceOf(IllegalArgumentException.class);
    }

    // ---- issueChallenge --------------------------------------------------

    @Test
    void issueChallengeStoresHashEnqueuesEmailAndReturnsRefNotRawCode() {
        User user = user(USER_ID, ORG_ID, true);
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID))
                .thenReturn(Optional.of(enabledSettings(DeliveryChannel.EMAIL)));
        when(challengeRepository.create(any())).thenAnswer(inv -> inv.getArgument(0));

        LoginChallengeResponse response = service.issueChallenge(user);

        ArgumentCaptor<TwoFactorChallenge> captor = ArgumentCaptor.forClass(TwoFactorChallenge.class);
        verify(challengeRepository).create(captor.capture());
        TwoFactorChallenge stored = captor.getValue();
        // Only the hash is persisted (64-hex), never the raw code.
        assertThat(stored.getCodeHash()).hasSize(64).matches("[0-9a-f]{64}");
        assertThat(stored.getChallengeRef()).isEqualTo(response.challengeRef());
        assertThat(stored.getConsumedAt()).isNull();
        assertThat(stored.getAttemptCount()).isZero();
        assertThat(stored.getExpiresAt()).isAfter(OffsetDateTime.now(ZoneOffset.UTC));

        assertThat(response.twoFactorRequired()).isTrue();
        assertThat(response.deliveryChannel()).isEqualTo("EMAIL");
        assertThat(response.maskedDestination()).doesNotContain("john@example.com");
        // The raw code never appears in any response field.
        assertThat(response.challengeRef()).doesNotContain(stored.getCodeHash());

        ArgumentCaptor<String> codeCaptor = ArgumentCaptor.forClass(String.class);
        verify(emailNotificationService).enqueueTwoFactorOtp(eq(ORG_ID), eq(USER_ID), eq("john@example.com"),
                eq("john"), codeCaptor.capture());
        // The delivered code hashes to the stored hash - proving the hash is of the OTP.
        assertThat(TokenHasher.sha256(codeCaptor.getValue())).isEqualTo(stored.getCodeHash());
    }

    @Test
    void issueChallengeUsesSmsChannelWhenConfigured() {
        User user = user(USER_ID, ORG_ID, true);
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID))
                .thenReturn(Optional.of(enabledSettings(DeliveryChannel.SMS)));
        when(challengeRepository.create(any())).thenAnswer(inv -> inv.getArgument(0));

        LoginChallengeResponse response = service.issueChallenge(user);

        assertThat(response.deliveryChannel()).isEqualTo("SMS");
        verify(smsNotificationService).enqueueSecurityNotification(eq(ORG_ID), eq(USER_ID),
                eq(user.getPhoneNumber()), eq(NotificationType.TWO_FACTOR_OTP), anyMap());
    }

    @Test
    void issueChallengeDoesNotThrowWhenProviderDisabled() {
        User user = user(USER_ID, ORG_ID, true);
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID))
                .thenReturn(Optional.of(enabledSettings(DeliveryChannel.EMAIL)));
        when(challengeRepository.create(any())).thenAnswer(inv -> inv.getArgument(0));
        // Simulate provider/config failure on delivery.
        doThrow(new IllegalStateException("provider disabled"))
                .when(emailNotificationService).enqueueTwoFactorOtp(anyLong(), anyLong(), any(), any(), any());

        LoginChallengeResponse response = service.issueChallenge(user);

        // Challenge still persisted despite delivery failure.
        assertThat(response.challengeRef()).isNotBlank();
        verify(challengeRepository).create(any());
    }

    // ---- verifyChallenge -------------------------------------------------

    @Test
    void verifyChallengeSuccessMarksConsumedAndReturnsUser() {
        String code = "123456";
        TwoFactorChallenge challenge = challenge(TokenHasher.sha256(code), 0,
                OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(5), null);
        when(challengeRepository.findByChallengeRef("ref")).thenReturn(Optional.of(challenge));
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID))
                .thenReturn(Optional.of(enabledSettings(DeliveryChannel.EMAIL)));
        when(challengeRepository.markConsumed(eq(1L), eq(ORG_ID), any()))
                .thenReturn(1);
        User user = user(USER_ID, ORG_ID, true);
        when(userRepository.findById(USER_ID)).thenReturn(Optional.of(user));

        User result = service.verifyChallenge("ref", code);

        assertThat(result).isSameAs(user);
        verify(challengeRepository).markConsumed(eq(1L), eq(ORG_ID), any());
        verify(challengeRepository, never()).incrementAttemptIfOpen(anyLong(), anyLong(), anyInt());
    }

    @Test
    void verifyChallengeWrongCodeIncrementsAttemptsAndFails() {
        TwoFactorChallenge challenge = challenge(TokenHasher.sha256("123456"), 0,
                OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(5), null);
        when(challengeRepository.findByChallengeRef("ref")).thenReturn(Optional.of(challenge));
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID))
                .thenReturn(Optional.of(enabledSettings(DeliveryChannel.EMAIL)));
        when(challengeRepository.incrementAttemptIfOpen(1L, ORG_ID, TwoFactorService.MAX_ATTEMPTS)).thenReturn(1);

        assertThatThrownBy(() -> service.verifyChallenge("ref", "000000"))
                .isInstanceOf(BadCredentialsException.class);
        verify(challengeRepository).incrementAttemptIfOpen(1L, ORG_ID, TwoFactorService.MAX_ATTEMPTS);
        verify(challengeRepository, never()).markConsumed(anyLong(), anyLong(), any());
    }

    @Test
    void verifyChallengeRejectedWhenTwoFactorDisabledAfterIssuance() {
        String code = "123456";
        TwoFactorChallenge challenge = challenge(TokenHasher.sha256(code), 0,
                OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(5), null);
        when(challengeRepository.findByChallengeRef("ref")).thenReturn(Optional.of(challenge));
        // 2FA was disabled between issuance and verification: settings now report not-enabled.
        when(settingsRepository.findByUserIdAndOrganizationId(USER_ID, ORG_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verifyChallenge("ref", code))
                .isInstanceOf(BadCredentialsException.class);
        // A valid code must not mint tokens once 2FA is disabled.
        verify(challengeRepository, never()).markConsumed(anyLong(), anyLong(), any());
        verify(userRepository, never()).findById(anyLong());
    }

    @Test
    void verifyChallengeRejectedWhenPurposeIsNotLogin() {
        String code = "123456";
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        TwoFactorChallenge challenge = new TwoFactorChallenge(1L, "ref", USER_ID, ORG_ID,
                TokenHasher.sha256(code), "STEP_UP", now.plusMinutes(5), null, 0, now);
        when(challengeRepository.findByChallengeRef("ref")).thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> service.verifyChallenge("ref", code))
                .isInstanceOf(BadCredentialsException.class);
        // A non-LOGIN challenge must never complete a login, regardless of a correct code.
        verify(challengeRepository, never()).markConsumed(anyLong(), anyLong(), any());
        verify(challengeRepository, never()).incrementAttemptIfOpen(anyLong(), anyLong(), anyInt());
        verify(userRepository, never()).findById(anyLong());
    }

    @Test
    void verifyChallengeExpiredFails() {
        TwoFactorChallenge challenge = challenge(TokenHasher.sha256("123456"), 0,
                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1), null);
        when(challengeRepository.findByChallengeRef("ref")).thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> service.verifyChallenge("ref", "123456"))
                .isInstanceOf(BadCredentialsException.class);
        verify(challengeRepository, never()).markConsumed(anyLong(), anyLong(), any());
        verify(challengeRepository, never()).incrementAttemptIfOpen(anyLong(), anyLong(), anyInt());
    }

    @Test
    void verifyChallengeAlreadyConsumedFails() {
        TwoFactorChallenge challenge = challenge(TokenHasher.sha256("123456"), 0,
                OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(5),
                OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(1));
        when(challengeRepository.findByChallengeRef("ref")).thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> service.verifyChallenge("ref", "123456"))
                .isInstanceOf(BadCredentialsException.class);
        verify(challengeRepository, never()).markConsumed(anyLong(), anyLong(), any());
    }

    @Test
    void verifyChallengeTooManyAttemptsFails() {
        TwoFactorChallenge challenge = challenge(TokenHasher.sha256("123456"), 5,
                OffsetDateTime.now(ZoneOffset.UTC).plusMinutes(5), null);
        when(challengeRepository.findByChallengeRef("ref")).thenReturn(Optional.of(challenge));

        assertThatThrownBy(() -> service.verifyChallenge("ref", "123456"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessageContaining("Too many");
        verify(challengeRepository, never()).markConsumed(anyLong(), anyLong(), any());
    }

    @Test
    void verifyChallengeUnknownRefFails() {
        when(challengeRepository.findByChallengeRef("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.verifyChallenge("missing", "123456"))
                .isInstanceOf(BadCredentialsException.class);
    }

    // ---- fixtures --------------------------------------------------------

    private TwoFactorSettings enabledSettings(DeliveryChannel channel) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new TwoFactorSettings(1L, USER_ID, ORG_ID, true, channel, now, now, 3L);
    }

    private TwoFactorChallenge challenge(String codeHash, int attempts, OffsetDateTime expiresAt,
                                         OffsetDateTime consumedAt) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new TwoFactorChallenge(1L, "ref", USER_ID, ORG_ID, codeHash, "LOGIN",
                expiresAt, consumedAt, attempts, now);
    }

    private User user(Long id, Long orgId, boolean active) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new User(id, orgId, "john", "hash", "John", active, now, now,
                "john@example.com", "+919876543210");
    }
}
