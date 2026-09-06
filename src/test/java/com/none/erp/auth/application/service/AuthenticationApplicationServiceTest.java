package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.AuthTokenResponse;
import com.none.erp.auth.application.dto.LoginChallengeResponse;
import com.none.erp.auth.application.dto.LoginRequest;
import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.PermissionRepository;
import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.communication.application.service.SmsNotificationService;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;
import com.none.erp.shared.infrastructure.security.JwtTokenService;
import com.none.erp.shared.infrastructure.security.TokenDenylistService;
import com.none.erp.user.domain.repository.UserStoreRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthenticationApplicationServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private JwtTokenService jwtTokenService;
    @Mock private PermissionRepository permissionRepository;
    @Mock private UserStoreRepository userStoreRepository;
    @Mock private RefreshTokenRepository refreshTokenRepository;
    @Mock private SmsNotificationService smsNotificationService;
    @Mock private UserIdentifierResolver userIdentifierResolver;
    @Mock private TwoFactorService twoFactorService;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private LoginAttemptService loginAttemptService;
    @Mock private TokenDenylistService tokenDenylistService;

    private AuthenticationApplicationService service;

    private static final String GENERIC_MESSAGE = "Invalid username or password";

    @BeforeEach
    void setUp() {
        service = new AuthenticationApplicationService(
                userRepository, passwordEncoder, jwtTokenService, permissionRepository,
                userStoreRepository, refreshTokenRepository, smsNotificationService, userIdentifierResolver,
                twoFactorService, refreshTokenService, loginAttemptService, tokenDenylistService);
    }

    private void stubAuthorizationLoad(User user) {
        when(passwordEncoder.matches("secret", user.getPasswordHash())).thenReturn(true);
        when(userRepository.findRoleCodesByUserId(user.getId())).thenReturn(List.of("MANAGER"));
        when(permissionRepository.findPermissionCodesByUserId(user.getId()))
                .thenReturn(List.of("sale:create"));
        when(userStoreRepository.findPrimaryStoreByUserId(user.getId())).thenReturn(Optional.of(5L));
        when(jwtTokenService.generateAccessToken(eq(user.getId()), eq(user.getOrganizationId()),
                eq(user.getUsername()), any(), any(), eq(Optional.of(5L)), eq(1L))).thenReturn("access-token");
        when(jwtTokenService.getExpirationInSeconds()).thenReturn(3600L);
        when(refreshTokenService.issueSession(eq(user.getId()), any(), any(), any()))
                .thenReturn(new RefreshTokenService.IssuedRefreshToken("refresh-token", 1L));
    }

    @Test
    void loginByUsernameIssuesTokensAndEnqueuesSecurityAlert() {
        User user = user();
        when(userIdentifierResolver.resolve("john")).thenReturn(Optional.of(user));
        stubAuthorizationLoad(user);

        AuthTokenResponse response = (AuthTokenResponse) service.login(
                new LoginRequest(null, "john", "secret"), "device", "1.2.3.4");

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isNotBlank();
        assertThat(response.expiresIn()).isEqualTo(3600L);
        verify(userRepository).findRoleCodesByUserId(user.getId());
        verify(permissionRepository).findPermissionCodesByUserId(user.getId());
        verify(userStoreRepository).findPrimaryStoreByUserId(user.getId());
        verify(refreshTokenService).issueSession(eq(user.getId()), any(), any(), isNull());
        verify(smsNotificationService).enqueueSecurityNotification(
                eq(user.getOrganizationId()), eq(user.getId()),
                eq(user.getPhoneNumber()), eq(NotificationType.LOGIN_SECURITY_ALERT),
                eq(Map.of("username", user.getUsername())));
    }

    @Test
    void loginByEmailUsesResolvedIdentifier() {
        User user = user();
        when(userIdentifierResolver.resolve("john@example.com")).thenReturn(Optional.of(user));
        stubAuthorizationLoad(user);

        AuthTokenResponse response = (AuthTokenResponse) service.login(
                new LoginRequest("john@example.com", null, "secret"), "device", "1.2.3.4");

        assertThat(response.accessToken()).isEqualTo("access-token");
        verify(userIdentifierResolver).resolve("john@example.com");
    }

    @Test
    void loginByPhoneUsesResolvedIdentifier() {
        User user = user();
        when(userIdentifierResolver.resolve("9876543210")).thenReturn(Optional.of(user));
        stubAuthorizationLoad(user);

        AuthTokenResponse response = (AuthTokenResponse) service.login(
                new LoginRequest("9876543210", null, "secret"), "device", "1.2.3.4");

        assertThat(response.accessToken()).isEqualTo("access-token");
        verify(userIdentifierResolver).resolve("9876543210");
    }

    @Test
    void loginPrefersIdentifierOverLegacyUsername() {
        User user = user();
        when(userIdentifierResolver.resolve("john@example.com")).thenReturn(Optional.of(user));
        stubAuthorizationLoad(user);

        service.login(new LoginRequest("john@example.com", "legacy", "secret"), "device", "1.2.3.4");

        verify(userIdentifierResolver).resolve("john@example.com");
    }

    @Test
    void loginWithWrongPasswordThrowsGenericBadCredentials() {
        User user = user();
        when(userIdentifierResolver.resolve("john")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("wrong", user.getPasswordHash())).thenReturn(false);

        assertThatThrownBy(() -> service.login(
                new LoginRequest(null, "john", "wrong"), "device", "1.2.3.4"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(GENERIC_MESSAGE);

        verifyNoInteractions(jwtTokenService, smsNotificationService, refreshTokenService);
        verify(loginAttemptService).recordFailure("john", "1.2.3.4");
    }

    @Test
    void loginWithUnknownIdentifierThrowsGenericBadCredentials() {
        when(userIdentifierResolver.resolve("ghost")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.login(
                new LoginRequest(null, "ghost", "secret"), "device", "1.2.3.4"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(GENERIC_MESSAGE);

        verifyNoInteractions(passwordEncoder, jwtTokenService, smsNotificationService);
        // Failures against unknown identifiers still count, so username spraying is throttled too.
        verify(loginAttemptService).recordFailure("ghost", "1.2.3.4");
    }

    @Test
    void loginWhenLockedIsRejectedBeforePasswordCheckWithGenericMessage() {
        when(loginAttemptService.isLocked("john", "1.2.3.4")).thenReturn(true);

        assertThatThrownBy(() -> service.login(
                new LoginRequest(null, "john", "secret"), "device", "1.2.3.4"))
                .isInstanceOf(BadCredentialsException.class)
                .hasMessage(GENERIC_MESSAGE);

        // A lockout must not reveal whether the account exists or reach the password check.
        verifyNoInteractions(userIdentifierResolver, passwordEncoder, jwtTokenService, smsNotificationService);
        verify(loginAttemptService, never()).recordFailure(anyString(), anyString());
    }

    @Test
    void successfulLoginClearsFailureCounter() {
        User user = user();
        when(userIdentifierResolver.resolve("john")).thenReturn(Optional.of(user));
        stubAuthorizationLoad(user);

        service.login(new LoginRequest(null, "john", "secret"), "device", "1.2.3.4");

        verify(loginAttemptService).recordSuccess("john", "1.2.3.4");
        verify(loginAttemptService, never()).recordFailure(anyString(), anyString());
    }

    @Test
    void loginWithInactiveUserThrowsIllegalState() {
        User user = inactiveUser();
        when(userIdentifierResolver.resolve("john")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret", user.getPasswordHash())).thenReturn(true);

        assertThatThrownBy(() -> service.login(
                new LoginRequest(null, "john", "secret"), "device", "1.2.3.4"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("deactivated");

        verifyNoInteractions(jwtTokenService, smsNotificationService);
    }

    @Test
    void loginWithTwoFactorDisabledIssuesTokens() {
        User user = user();
        when(userIdentifierResolver.resolve("john")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret", user.getPasswordHash())).thenReturn(true);
        when(twoFactorService.isEnabled(user.getId(), user.getOrganizationId())).thenReturn(false);
        stubTokenIssuance(user);

        Object response = service.login(new LoginRequest(null, "john", "secret"), "device", "1.2.3.4");

        assertThat(response).isInstanceOf(AuthTokenResponse.class);
        assertThat(((AuthTokenResponse) response).accessToken()).isEqualTo("access-token");
        verify(twoFactorService, never()).issueChallenge(any());
        verify(refreshTokenService).issueSession(eq(user.getId()), any(), any(), isNull());
    }

    @Test
    void loginWithTwoFactorEnabledReturnsChallengeAndNoTokens() {
        User user = user();
        when(userIdentifierResolver.resolve("john")).thenReturn(Optional.of(user));
        when(passwordEncoder.matches("secret", user.getPasswordHash())).thenReturn(true);
        when(twoFactorService.isEnabled(user.getId(), user.getOrganizationId())).thenReturn(true);
        LoginChallengeResponse challenge = LoginChallengeResponse.of("ref-123", "EMAIL", "j***@example.com");
        when(twoFactorService.issueChallenge(user)).thenReturn(challenge);

        Object response = service.login(new LoginRequest(null, "john", "secret"), "device", "1.2.3.4");

        assertThat(response).isInstanceOf(LoginChallengeResponse.class);
        LoginChallengeResponse body = (LoginChallengeResponse) response;
        assertThat(body.twoFactorRequired()).isTrue();
        assertThat(body.challengeRef()).isEqualTo("ref-123");
        verify(twoFactorService).issueChallenge(user);
        verifyNoInteractions(jwtTokenService, refreshTokenService);
    }

    @Test
    void verifyTwoFactorIssuesTokensForVerifiedUser() {
        User user = user();
        when(twoFactorService.verifyChallenge("ref-123", "654321")).thenReturn(user);
        stubTokenIssuance(user);

        AuthTokenResponse response = service.verifyTwoFactor("ref-123", "654321", "device", "1.2.3.4");

        assertThat(response.accessToken()).isEqualTo("access-token");
        assertThat(response.refreshToken()).isNotBlank();
        verify(twoFactorService).verifyChallenge("ref-123", "654321");
        verify(refreshTokenService).issueSession(eq(user.getId()), any(), any(), isNull());
        verify(smsNotificationService).enqueueSecurityNotification(
                eq(user.getOrganizationId()), eq(user.getId()),
                eq(user.getPhoneNumber()), eq(NotificationType.LOGIN_SECURITY_ALERT),
                eq(Map.of("username", user.getUsername())));
    }

    private void stubTokenIssuance(User user) {
        when(userRepository.findRoleCodesByUserId(user.getId())).thenReturn(List.of("MANAGER"));
        when(permissionRepository.findPermissionCodesByUserId(user.getId())).thenReturn(List.of("sale:create"));
        when(userStoreRepository.findPrimaryStoreByUserId(user.getId())).thenReturn(Optional.of(5L));
        when(jwtTokenService.generateAccessToken(eq(user.getId()), eq(user.getOrganizationId()),
                eq(user.getUsername()), any(), any(), eq(Optional.of(5L)), eq(1L))).thenReturn("access-token");
        when(jwtTokenService.getExpirationInSeconds()).thenReturn(3600L);
        when(refreshTokenService.issueSession(eq(user.getId()), any(), any(), any()))
                .thenReturn(new RefreshTokenService.IssuedRefreshToken("refresh-token", 1L));
    }

    private User user() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new User(7L, 42L, "john", "hash", "John", true,
                now, now, "john@example.com", "+919876543210");
    }

    private User inactiveUser() {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new User(7L, 42L, "john", "hash", "John", false,
                now, now, "john@example.com", "+919876543210");
    }

    private User userInOrg(long id, long orgId) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        return new User(id, orgId, "target", "hash", "Target", true,
                now, now, "target@example.com", "+910000000000");
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void forceLogoutRevokesTokensForTargetInSameOrganization() {
        CurrentUserContext.set(1L, 42L, List.of("ORG_ADMIN"));
        when(userRepository.findById(7L)).thenReturn(Optional.of(userInOrg(7L, 42L)));

        service.forceLogoutUser(7L);

        verify(refreshTokenRepository).revokeAllForUserInOrganization(7L, 42L);
    }

    @Test
    void forceLogoutRejectsTargetInAnotherOrganizationAsNotFound() {
        CurrentUserContext.set(1L, 42L, List.of("ORG_ADMIN"));
        when(userRepository.findById(7L)).thenReturn(Optional.of(userInOrg(7L, 99L)));

        assertThatThrownBy(() -> service.forceLogoutUser(7L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");

        // No revocation must reach the database for a cross-tenant target.
        verify(refreshTokenRepository, never()).revokeAllForUserInOrganization(anyLong(), anyLong());
    }

    @Test
    void forceLogoutBySuperAdminMayActAcrossOrganizations() {
        CurrentUserContext.set(1L, 42L, List.of("SUPERADMIN"));
        when(userRepository.findById(7L)).thenReturn(Optional.of(userInOrg(7L, 99L)));

        service.forceLogoutUser(7L);

        verify(refreshTokenRepository).revokeAllForUserInOrganization(7L, 99L);
    }

    @Test
    void forceLogoutRejectsUnknownUser() {
        CurrentUserContext.set(1L, 42L, List.of("ORG_ADMIN"));
        when(userRepository.findById(7L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.forceLogoutUser(7L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("not found");
        verify(refreshTokenRepository, never()).revokeAllForUserInOrganization(anyLong(), anyLong());
    }
}
