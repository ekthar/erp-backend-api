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
     * Validates a presented refresh token and rotates it. On success the presented token is revoked
     * and a new token in the same family is returned. If the presented token is unknown, expired, or
     * already rotated/revoked, the call fails; in the already-seen-but-invalid case the whole family
     * is revoked to contain a possible replay of a stolen token.
     */
    @Transactional
    public Rotation rotate(String presentedToken, String deviceInfo, String ipAddress) {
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
        String newRawToken = insertToken(userId, family, deviceInfo, ipAddress);
        Long newId = refreshTokenRepository.findIdByTokenHash(TokenHasher.sha256(newRawToken));

        // Atomic check-and-claim: a single conditional UPDATE refuses a token that was already
        // revoked or rotated, closing the read-then-write window between the lookup above and the
        // rotation. Losing the race means two clients presented the same token — reuse detection.
        int claimed = refreshTokenRepository.markReplaced(currentId, newId, OffsetDateTime.now());
        if (claimed == 0) {
            refreshTokenRepository.revokeFamily(family);
            throw new BadCredentialsException("Refresh token reuse detected");
        }

        return new Rotation(userId, newRawToken);
    }

    /** Revokes a single token (logout of one device). Unknown tokens are silently ignored. */
    @Transactional
    public void revoke(String presentedToken) {
        refreshTokenRepository.revokeByTokenHash(TokenHasher.sha256(presentedToken));
    }

    private String insertToken(Long userId, UUID family, String deviceInfo, String ipAddress) {
        String rawToken = generateRawToken();
        OffsetDateTime now = OffsetDateTime.now();
        refreshTokenRepository.insertToken(userId, TokenHasher.sha256(rawToken), family, deviceInfo, ipAddress,
                now.plusDays(LIFETIME_DAYS), now);
        return rawToken;
    }

    private String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    /** Result of a successful rotation: the owning user and the freshly minted raw token. */
    public record Rotation(Long userId, String rawToken) {
    }
}
