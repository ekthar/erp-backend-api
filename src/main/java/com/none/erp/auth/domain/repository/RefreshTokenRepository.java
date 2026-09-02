package com.none.erp.auth.domain.repository;

import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

/**
 * Persistence port over user_refresh_tokens: issuance, rotation bookkeeping, and the revocation
 * paths (single token, whole family, whole user, organization-scoped force logout). Only hashed
 * tokens ever reach this port; raw tokens stay in the service layer.
 */
public interface RefreshTokenRepository {

    void revokeAllForUser(Long userId);

    /**
     * Revokes every active token of a user, constrained by an explicit organization predicate as
     * defence in depth for cross-tenant force-logout.
     */
    void revokeAllForUserInOrganization(Long userId, Long organizationId);

    Optional<RefreshTokenRow> findByTokenHash(String tokenHash);

    Long findIdByTokenHash(String tokenHash);

    void insertToken(Long userId, String tokenHash, UUID tokenFamily, String deviceInfo, String ipAddress,
                     OffsetDateTime expiresAt, OffsetDateTime createdAt);

    /**
     * Atomically revokes the presented token and links it to its replacement (rotation). The
     * update only matches a token that is neither revoked nor already rotated, so two concurrent
     * rotations of the same token cannot both succeed. Returns the number of affected rows:
     * 0 means the token was already retired and the caller must treat it as reuse.
     */
    int markReplaced(Long tokenId, Long replacedById, OffsetDateTime rotatedAt);

    /** Revokes a single token by hash. Unknown tokens are silently ignored. */
    void revokeByTokenHash(String tokenHash);

    /** Revokes every live token in a family (reuse detection). */
    void revokeFamily(UUID tokenFamily);

    /** Projection of a user_refresh_tokens row consumed by the rotation flow. */
    record RefreshTokenRow(Long id, Long userId, UUID tokenFamily, Boolean revoked,
                           OffsetDateTime expiresAt, Long replacedById) { }
}
