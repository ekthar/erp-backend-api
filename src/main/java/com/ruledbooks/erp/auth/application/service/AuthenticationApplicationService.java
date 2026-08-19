package com.ruledbooks.erp.auth.application.service;

import com.ruledbooks.erp.auth.application.dto.AuthTokenResponse;
import com.ruledbooks.erp.auth.application.dto.LoginRequest;
import com.ruledbooks.erp.auth.domain.model.User;
import com.ruledbooks.erp.auth.domain.repository.UserRepository;
import com.ruledbooks.erp.shared.infrastructure.security.JwtTokenService;
import org.jooq.DSLContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.ruledbooks.erp.auth.domain.repository.PermissionRepository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Service
public class AuthenticationApplicationService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenService jwtTokenService;
    private final DSLContext dsl;
    private final PermissionRepository permissionRepository;

    public AuthenticationApplicationService(UserRepository userRepository,
                                            PasswordEncoder passwordEncoder,
                                            JwtTokenService jwtTokenService,
                                            PermissionRepository permissionRepository,
                                            DSLContext dsl) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenService = jwtTokenService;
        this.dsl = dsl;
        this.permissionRepository = permissionRepository;

    }

    @Transactional
    public AuthTokenResponse login(LoginRequest request, String deviceInfo, String ipAddress) {
        User user = userRepository.findByUsername(request.username())
                .orElseThrow(() -> new BadCredentialsException("Invalid username or password"));

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BadCredentialsException("Invalid username or password");
        }

        if (!user.isActive()) {
            throw new IllegalStateException("User account is deactivated.");
        }

        List<String> roles = userRepository.findRoleCodesByUserId(user.getId());
        List<String> permissions = permissionRepository.findPermissionCodesByUserId(user.getId());

        // 1. Generate short-lived Access Token (15 mins - configured in application.properties)
        String accessToken = jwtTokenService.generateAccessToken(
                user.getId(),
                user.getOrganizationId(),
                user.getUsername(),
                roles,
                permissions
        );

        // 2. Generate opaque Refresh Token (UUID string)
        String refreshToken = UUID.randomUUID().toString();
        OffsetDateTime refreshTokenExpiry = OffsetDateTime.now().plusDays(7);

        // 3. Persist Refresh Token into Database
        dsl.insertInto(table("user_refresh_tokens"))
                .set(field("user_id"), user.getId())
                .set(field("token_hash"), refreshToken)
                .set(field("device_info"), deviceInfo)
                .set(field("ip_address"), ipAddress)
                .set(field("expires_at"), refreshTokenExpiry)
                .set(field("revoked"), false)
                .set(field("created_at"), OffsetDateTime.now())
                .execute();

        return AuthTokenResponse.of(accessToken, refreshToken, jwtTokenService.getExpirationInSeconds());
    }

    // --- FORCEFUL LOGOUT / REVOCATION FEATURES ---

    /**
     * Revokes a specific refresh token (User logout from current device)
     */
    @Transactional
    public void logout(String refreshToken) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("token_hash", String.class).eq(refreshToken))
                .execute();
    }

    /**
     * Admin capability: Forcefully logs out a user from ALL sessions/devices
     */
    @Transactional
    public void forceLogoutUser(Long userId) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked"), true)
                .where(field("user_id", Long.class).eq(userId))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }

    /**
     * Exchange a valid refresh token for a fresh access token
     */
    @Transactional
    public AuthTokenResponse refreshAccessToken(String refreshToken) {
        var tokenRecord = dsl.selectFrom(table("user_refresh_tokens"))
                .where(field("token_hash", String.class).eq(refreshToken))
                .and(field("revoked", Boolean.class).eq(false))
                .and(field("expires_at", OffsetDateTime.class).gt(OffsetDateTime.now()))
                .fetchOptional()
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired refresh token"));

        Long userId = tokenRecord.get("user_id", Long.class);
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new BadCredentialsException("User no longer exists"));

        if (!user.isActive()) {
            throw new IllegalStateException("User account has been deactivated.");
        }

        List<String> roles = userRepository.findRoleCodesByUserId(user.getId());
        List<String> permissions = permissionRepository.findPermissionCodesByUserId(user.getId());

        String newAccessToken = jwtTokenService.generateAccessToken(
                user.getId(),
                user.getOrganizationId(),
                user.getUsername(),
                roles,
                permissions
        );

        return AuthTokenResponse.of(newAccessToken, refreshToken, jwtTokenService.getExpirationInSeconds());
    }
}