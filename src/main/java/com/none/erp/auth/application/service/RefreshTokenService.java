package com.none.erp.auth.application.service;

import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import com.none.erp.auth.domain.repository.RefreshTokenRepository.RefreshTokenRow;
import com.none.erp.communication.infrastructure.crypto.TokenHasher;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.HexFormat;
import java.util.UUID;

/**
 * Owns the refresh-token lifecycle: issuance, rotation, revocation, and reuse detection. Splitting
 * this out of {@link AuthenticationApplicationService} keeps the highest-risk credential flow in one
 * cohesive, independently testable place.
 *
 * <p>The raw token is a 256-bit random value returned to the client exactly once. Only its SHA-256
 * hash is persisted (the {@code token_hash} column), matching how OTP and password-reset tokens are
 * stored, so a database read never yields a usable credential. Every refresh rotates the token: the
 * presented token is revoked and a fresh one is issued in the same {@code token_family}. Presenting a
 * token that has already been rotated or revoked is treated as theft and revokes the entire family.
 */
@Service
public class RefreshTokenService {

    private static final int TOKEN_BYTES = 32;
    private static final int LIFETIME_DAYS = 7;
    private static final int DEVICE_NAME_MAX_LENGTH = 120;

    private final RefreshTokenRepository refreshTokenRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    public RefreshTokenService(RefreshTokenRepository refreshTokenRepository) {
        this.refreshTokenRepository = refreshTokenRepository;
    }

    /**
     * Issues the first refresh token of a new family for a freshly authenticated session and returns
     * the raw token (the only time it exists outside the client).
     */
    @Transactional
    public String issue(Long userId, String deviceInfo, String ipAddress) {
        return insertToken(userId, UUID.randomUUID(), deviceInfo, ipAddress);
    }

    /**
     * Session-aware issuance: same as {@link #issue} but also records the optional client-supplied
     * device label ({@code device_name}) and resolves the new row's id, which the caller stamps into
     * the access token as the {@code sid} claim so the session-management endpoints can identify the
     * caller's current session. Each rotation inserts a fresh row, so {@code last_used_at} equals
     * the issuance time of that row — every refresh therefore bumps the session's last-use stamp.
     */
    @Transactional
    public IssuedRefreshToken issueSession(Long userId, String deviceInfo, String ipAddress, String deviceName) {
        String rawToken = insertToken(userId, UUID.randomUUID(), deviceInfo, ipAddress, deviceName);
        Long sessionId = refreshTokenRepository.findIdByTokenHash(TokenHasher.sha256(rawToken));
        return new IssuedRefreshToken(rawToken, sessionId);
    }

    /**
     * Validates a presented refresh token and rotates it. On success the presented token is revoked
     * and a new token in the same family is returned. If the presented token is unknown, expired, or
     * already rotated/revoked, the call fails; in the already-seen-but-invalid case the whole family
     * is revoked to contain a possible replay of a stolen token.
     */
    @Transactional
    public Rotation rotate(String presentedToken, String deviceInfo, String ipAddress) {
        return rotateSession(presentedToken, deviceInfo, ipAddress, null);
    }

    /**
     * Session-aware rotation: identical to {@link #rotate(String, String, String)} plus the optional
     * client-supplied device label, which is written onto the replacement row so the sessions list
     * reflects the device actually used, and the replacement row's id is returned as the session id
     * for the access token's {@code sid} claim.
     */
    @Transactional
    public Rotation rotateSession(String presentedToken, String deviceInfo, String ipAddress, String deviceName) {
        String presentedHash = TokenHasher.sha256(presentedToken);

        RefreshTokenRow record = refreshTokenRepository.findByTokenHash(presentedHash)
                .orElseThrow(() -> new BadCredentialsException("Invalid or expired refresh token"));

        UUID family = record.tokenFamily();
        boolean revoked = Boolean.TRUE.equals(record.revoked());
        boolean expired = record.expiresAt().isBefore(OffsetDateTime.now());
        boolean alreadyRotated = record.replacedById() != null;

        if (revoked || alreadyRotated) {
            // A token that was already retired is being presented again: assume the lineage is
            // compromised and revoke every live token in the family.
            refreshTokenRepository.revokeFamily(family);
            throw new BadCredentialsException("Refresh token reuse detected");
        }
        if (expired) {
            throw new BadCredentialsException("Invalid or expired refresh token");
        }

        Long userId = record.userId();
        Long currentId = record.id();

        // Insert the replacement first so the conditional claim can link to it. If the claim below
        // loses the race, the new token belongs to the same family and is revoked along with it.
        String newRawToken = insertToken(userId, family, deviceInfo, ipAddress, deviceName);
        Long newId = refreshTokenRepository.findIdByTokenHash(TokenHasher.sha256(newRawToken));

        // Atomic check-and-claim: a single conditional UPDATE refuses a token that was already
        // revoked or rotated, closing the read-then-write window between the lookup above and the
        // rotation. Losing the race means two clients presented the same token — reuse detection.
        int claimed = refreshTokenRepository.markReplaced(currentId, newId, OffsetDateTime.now());
        if (claimed == 0) {
            refreshTokenRepository.revokeFamily(family);
            throw new BadCredentialsException("Refresh token reuse detected");
        }

        return new Rotation(userId, newRawToken, newId);
    }

    /** Revokes a single token (logout of one device). Unknown tokens are silently ignored. */
    @Transactional
    public void revoke(String presentedToken) {
        refreshTokenRepository.revokeByTokenHash(TokenHasher.sha256(presentedToken));
    }

    private String insertToken(Long userId, UUID family, String deviceInfo, String ipAddress) {
        return insertToken(userId, family, deviceInfo, ipAddress, null);
    }

    private String insertToken(Long userId, UUID family, String deviceInfo, String ipAddress, String deviceName) {
        String rawToken = generateRawToken();
        OffsetDateTime now = OffsetDateTime.now();
        refreshTokenRepository.insertToken(userId, TokenHasher.sha256(rawToken), family, deviceInfo, ipAddress,
                now.plusDays(LIFETIME_DAYS), now, normalizeDeviceName(deviceName), now);
        return rawToken;
    }

    /** The device_name column is VARCHAR(120); an over-long client label is truncated, never rejected. */
    private String normalizeDeviceName(String deviceName) {
        if (deviceName == null || deviceName.isBlank()) {
            return null;
        }
        String trimmed = deviceName.trim();
        return trimmed.length() <= DEVICE_NAME_MAX_LENGTH
                ? trimmed
                : trimmed.substring(0, DEVICE_NAME_MAX_LENGTH);
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /** Result of a successful rotation: the owning user, the raw token, and its session row id. */
    public record Rotation(Long userId, String rawToken, Long sessionId) {
    }

    /** A freshly issued refresh token plus the session row id backing it. */
    public record IssuedRefreshToken(String rawToken, Long sessionId) {
    }
}
