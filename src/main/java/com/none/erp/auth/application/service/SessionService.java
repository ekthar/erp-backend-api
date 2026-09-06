package com.none.erp.auth.application.service;

import com.none.erp.auth.application.dto.SessionDto;
import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import com.none.erp.auth.domain.repository.RefreshTokenRepository.SessionRow;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.JwtTokenService;
import com.none.erp.shared.infrastructure.security.TokenDenylistService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

/**
 * Session management for the current user: list active refresh sessions, revoke one device,
 * or revoke every other device. Refresh-token rows are scoped by {@code user_id} on every
 * query, so a caller can only ever see and revoke their own sessions; the access tokens
 * minted for a revoked session are denylisted by the session id ({@code sid} claim) for the
 * remaining access-token lifetime, cutting the device off immediately instead of at token
 * expiry.
 */
@Service
public class SessionService {

    private static final Logger log = LoggerFactory.getLogger(SessionService.class);

    private final RefreshTokenRepository refreshTokenRepository;
    private final TokenDenylistService tokenDenylistService;
    private final JwtTokenService jwtTokenService;

    public SessionService(RefreshTokenRepository refreshTokenRepository,
                          TokenDenylistService tokenDenylistService,
                          JwtTokenService jwtTokenService) {
        this.refreshTokenRepository = refreshTokenRepository;
        this.tokenDenylistService = tokenDenylistService;
        this.jwtTokenService = jwtTokenService;
    }

    /** Lists the caller's active sessions, flagging the one the current request came from. */
    @Transactional(readOnly = true)
    public List<SessionDto.SessionView> listCurrentSessions(Long currentSessionId) {
        Long userId = requiredUserId();
        return refreshTokenRepository.findActiveSessions(userId).stream()
                .map(row -> toView(row, currentSessionId))
                .toList();
    }

    /**
     * Revokes one of the caller's sessions (logout of one device). The session must belong to
     * the caller; anything else is reported as not found so the endpoint cannot be used to
     * probe other users' session ids.
     */
    @Transactional
    public void revokeSession(Long sessionId) {
        Long userId = requiredUserId();
        SessionRow row = refreshTokenRepository.findSessionForUser(userId, sessionId)
                .orElseThrow(() -> new IllegalArgumentException("Session not found: " + sessionId));
        refreshTokenRepository.revokeSessionForUser(userId, sessionId);
        denylistOutstandingTokens(row.id());
    }

    /**
     * Revokes every active session of the caller except the current one (null {@code currentSessionId}
     * — an access token without the sid claim — revokes all of them). Returns the number of
     * sessions revoked.
     */
    @Transactional
    public int revokeAllOtherSessions(Long currentSessionId) {
        Long userId = requiredUserId();
        // Denylist the outstanding access tokens of every session that is about to die so the
        // revocation takes effect immediately; the current session's tokens stay valid.
        refreshTokenRepository.findActiveSessions(userId).stream()
                .map(SessionRow::id)
                .filter(id -> currentSessionId == null || !currentSessionId.equals(id))
                .forEach(this::denylistOutstandingTokens);
        return refreshTokenRepository.revokeAllExceptForUser(userId, currentSessionId);
    }

    private SessionDto.SessionView toView(SessionRow row, Long currentSessionId) {
        boolean current = currentSessionId != null && currentSessionId.equals(row.id());
        return new SessionDto.SessionView(row.id(), row.deviceName(), row.deviceInfo(), row.ipAddress(),
                row.createdAt(), row.lastUsedAt(), row.expiresAt(), current);
    }

    private void denylistOutstandingTokens(Long sessionId) {
        try {
            tokenDenylistService.revokeSession(sessionId, Duration.ofMillis(jwtTokenService.getExpirationInMs()));
        } catch (Exception e) {
            // A denylist problem (e.g. Redis outage) must not fail the revocation: the refresh
            // token is already dead in the database, so at worst old access tokens survive until
            // their short natural expiry.
            log.warn("Session {} was revoked but its access tokens could not be denylisted: {}",
                    sessionId, e.getMessage());
        }
    }

    private Long requiredUserId() {
        return CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("No authenticated user in the current context"));
    }
}
