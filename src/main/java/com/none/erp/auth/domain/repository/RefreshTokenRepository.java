package com.none.erp.auth.domain.repository;

import java.time.OffsetDateTime;
import java.util.List;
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
     * Full form recording the optional client-supplied device label and the last-use stamp
     * (each rotation inserts a fresh row, so lastUsedAt == issuance time of that row).
     */
    void insertToken(Long userId, String tokenHash, UUID tokenFamily, String deviceInfo, String ipAddress,
                     OffsetDateTime expiresAt, OffsetDateTime createdAt, String deviceName,
                     OffsetDateTime lastUsedAt);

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

    /**
     * Lists the active (not revoked, not expired) refresh sessions of a user, newest first.
     * Backs the session-management list endpoint; only rows owned by the user are returned.
     */
    List<SessionRow> findActiveSessions(Long userId);

    /**
     * Loads a single refresh session, constrained to the owning user so the session-management
     * endpoints can never touch another user's session.
     */
    Optional<SessionRow> findSessionForUser(Long userId, Long sessionId);

    /**
     * Revokes one refresh session of the given user. Returns the number of affected rows
     * (0 when the session does not exist, is already revoked, or belongs to someone else).
     */
    int revokeSessionForUser(Long userId, Long sessionId);

    /**
     * Revokes every active session of the user except {@code keepSessionId} (null keeps none).
     * Returns the number of revoked rows.
     */
    int revokeAllExceptForUser(Long userId, Long keepSessionId);

    /** Projection of a user_refresh_tokens row for the session-management endpoints. */
    record SessionRow(Long id, String deviceName, String deviceInfo, String ipAddress,
                      OffsetDateTime createdAt, OffsetDateTime lastUsedAt, OffsetDateTime expiresAt) { }

    /** Projection of a user_refresh_tokens row consumed by the rotation flow. */
    record RefreshTokenRow(Long id, Long userId, UUID tokenFamily, Boolean revoked,
                           OffsetDateTime expiresAt, Long replacedById) { }
}
