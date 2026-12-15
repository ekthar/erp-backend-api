package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.AuthTokenResponse;
import com.none.erp.auth.application.dto.LoginRequest;
import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import com.none.erp.auth.domain.repository.UserRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.JwtTokenService;
import com.none.erp.shared.infrastructure.security.TokenDenylistService;
import com.none.erp.user.domain.repository.UserStoreRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.none.erp.auth.domain.repository.PermissionRepository;
import com.none.erp.communication.application.service.SmsNotificationService;
import com.none.erp.communication.domain.model.CommunicationModels.NotificationType;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class AuthenticationApplicationService {

    private static final Logger LOGGER = LoggerFactory.getLogger(AuthenticationApplicationService.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PermissionRepository permissionRepository;
    private final UserStoreRepository userStoreRepository;
    private final SmsNotificationService smsNotificationService;
    private final UserIdentifierResolver userIdentifierResolver;
    private final TwoFactorService twoFactorService;
    private final RefreshTokenService refreshTokenService;
    private final LoginAttemptService loginAttemptService;
    private final TokenDenylistService tokenDenylistService;

    public AuthenticationApplicationService(UserRepository userRepository,
                                            PasswordEncoder passwordEncoder,
                                            JwtTokenService jwtTokenService,
                                            PermissionRepository permissionRepository,
                                            UserStoreRepository userStoreRepository,
                                            RefreshTokenRepository refreshTokenRepository,
                                            SmsNotificationService smsNotificationService,
                                            UserIdentifierResolver userIdentifierResolver,
                                            TwoFactorService twoFactorService,
                                            RefreshTokenService refreshTokenService,
                                            LoginAttemptService loginAttemptService,
                                            TokenDenylistService tokenDenylistService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.refreshTokenRepository = refreshTokenRepository;
        this.permissionRepository = permissionRepository;
        this.userStoreRepository = userStoreRepository;
        this.smsNotificationService = smsNotificationService;
        this.userIdentifierResolver = userIdentifierResolver;
        this.twoFactorService = twoFactorService;
        this.refreshTokenService = refreshTokenService;
        this.loginAttemptService = loginAttemptService;
        this.tokenDenylistService = tokenDenylistService;
    }

    /**
     * Authenticates a user by password. When 2FA is disabled the real tokens are issued (single
     * step, unchanged behaviour). When 2FA is enabled NO tokens are issued; a pending
     * {@link LoginChallengeResponse} is returned and an OTP is enqueued for delivery. The caller
     * then completes login via {@link #verifyTwoFactor(String, String, String, String)}.
     */
    @Transactional
    public Object login(LoginRequest request, String deviceInfo, String ipAddress) {
        String identifier = request.resolveIdentifier();

        // A locked identifier/IP pair is rejected before the password is checked, and with the same
        // generic message as a bad password so a lockout cannot be used to confirm an account exists.
        if (loginAttemptService.isLocked(identifier, ipAddress)) {
            throw new BadCredentialsException("Invalid username or password");
        }

        Optional<User> resolved = userIdentifierResolver.resolve(identifier);
        if (resolved.isEmpty()) {
            loginAttemptService.recordFailure(identifier, ipAddress);
            throw new BadCredentialsException("Invalid username or password");
        }
        User user = resolved.get();

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            loginAttemptService.recordFailure(identifier, ipAddress);
            throw new BadCredentialsException("Invalid username or password");
        }

        if (!user.isActive()) {
            throw new IllegalStateException("User account is deactivated.");
        }

        // Credentials are valid: clear the failure counter so a legitimate user is never penalised
        // by earlier typos, then continue to token issuance (or the 2FA challenge).
        loginAttemptService.recordSuccess(identifier, ipAddress);

        if (twoFactorService.isEnabled(user.getId(), user.getOrganizationId())) {
            // Two-step login: password verified, but tokens are withheld until the OTP is verified.
            return twoFactorService.issueChallenge(user);
        }

        return issueTokens(user, deviceInfo, ipAddress);
    }

    /**
     * Completes a two-step login: validates the OTP for the challenge and, on success, issues the
     * real tokens using the same issuance tail as direct login (one function, one responsibility).
     */
    @Transactional
    public AuthTokenResponse verifyTwoFactor(String challengeRef, String code, String deviceInfo, String ipAddress) {
        User user = twoFactorService.verifyChallenge(challengeRef, code);
        return issueTokens(user, deviceInfo, ipAddress);
    }

    /**
     * Shared token-issuance tail reused by direct login and the 2FA verify path: loads roles,
     * permissions, and primary store, mints the JWT, stores a refresh token, and enqueues the
     * login security alert.
     */
    private AuthTokenResponse issueTokens(User user, String deviceInfo, String ipAddress) {
        List<String> roles = userRepository.findRoleCodesByUserId(user.getId());
        List<String> permissions = permissionRepository.findPermissionCodesByUserId(user.getId());
        Optional<Long> userStoreId = this.userStoreRepository.findPrimaryStoreByUserId(user.getId());

        // The refresh token (its session row id) is minted first so the access token can carry
        // the sid claim: the session-management endpoints use it to flag/keep the current session.
        RefreshTokenService.IssuedRefreshToken refresh =
                refreshTokenService.issueSession(user.getId(), deviceInfo, ipAddress, null);

        String accessToken = jwtTokenService.generateAccessToken(
                user.getId(),
                user.getOrganizationId(),
                user.getUsername(),
                roles,
                permissions,
                userStoreId,
                refresh.sessionId()
        );

        smsNotificationService.enqueueSecurityNotification(
                user.getOrganizationId(), user.getId(), user.getPhoneNumber(),
                NotificationType.LOGIN_SECURITY_ALERT, Map.of("username", user.getUsername()));

        return AuthTokenResponse.of(accessToken, refresh.rawToken(), jwtTokenService.getExpirationInSeconds());
    }

    @Transactional
    public void logout(String refreshToken) {
        refreshTokenService.revoke(refreshToken);
    }

    /**
     * Revokes all active refresh tokens for a target user. The target is first resolved and
     * confirmed to belong to the caller's organization: a regular administrator can only force-logout
     * users within their own tenant, while a super administrator may act across tenants. A target in
     * another organization is reported as not found so the operation cannot be used to probe which
     * user IDs exist in other tenants. The revoke itself carries an explicit organization predicate as
     * defence in depth.
     */
    @Transactional
    public void forceLogoutUser(Long userId) {
        User target = userRepository.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));

        Long callerOrganizationId = CurrentUserContext.getEffectiveOrganizationId();
        boolean crossTenant = callerOrganizationId != null
                && !callerOrganizationId.equals(target.getOrganizationId());
        if (crossTenant) {
            // Same response as a genuinely unknown user: do not confirm the target exists elsewhere.
            throw new IllegalArgumentException("User not found.");
        }

        refreshTokenRepository.revokeAllForUserInOrganization(userId, target.getOrganizationId());

        // Refresh tokens are revoked above, but outstanding access tokens remain valid until
        // expiry. Refresh-token rows do not record the access-token jti, so per-token revocation
        // is impossible retroactively; denylist the subject for one access-token lifetime, which
        // covers every outstanding token and self-cleans afterwards.
        tokenDenylistService.revokeAllForUser(userId, Duration.ofMillis(jwtTokenService.getExpirationInMs()));
        LOGGER.info("Force logout completed for user {}", userId);
    }

    @Transactional
    public AuthTokenResponse refreshAccessToken(String refreshToken, String deviceInfo, String ipAddress) {
        return refreshAccessToken(refreshToken, deviceInfo, ipAddress, null);
    }

    /**
     * Session-aware refresh: the optional client-supplied device label is recorded onto the
     * replacement session row (null-safe — older clients omit it), and the new access token is
     * bound to the replacement session via the sid claim.
     */
    @Transactional
    public AuthTokenResponse refreshAccessToken(String refreshToken, String deviceInfo, String ipAddress,
                                                String deviceName) {
        RefreshTokenService.Rotation rotation =
                refreshTokenService.rotateSession(refreshToken, deviceInfo, ipAddress, deviceName);

        User user = userRepository.findById(rotation.userId())
                .orElseThrow(() -> new BadCredentialsException("User no longer exists"));

        if (!user.isActive()) {
            throw new IllegalStateException("User account has been deactivated.");
        }

        List<String> roles = userRepository.findRoleCodesByUserId(user.getId());
        List<String> permissions = permissionRepository.findPermissionCodesByUserId(user.getId());
        Optional<Long> userStoreId = this.userStoreRepository.findPrimaryStoreByUserId(user.getId());
        String newAccessToken = jwtTokenService.generateAccessToken(
                user.getId(),
                user.getOrganizationId(),
                user.getUsername(),
                roles,
                permissions,
                userStoreId,
                rotation.sessionId()
        );

        return AuthTokenResponse.of(newAccessToken, rotation.rawToken(), jwtTokenService.getExpirationInSeconds());
    }
}