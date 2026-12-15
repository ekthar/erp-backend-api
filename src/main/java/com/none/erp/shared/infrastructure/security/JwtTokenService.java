package com.none.erp.shared.infrastructure.security;

import com.none.erp.shared.application.service.SystemConfigService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Issues and validates access tokens. Beyond the signature it now asserts the issuer and audience,
 * stamps a unique token id ({@code jti}) so individual tokens can be revoked, and resolves the
 * signing key by key id ({@code kid}) so the signing secret can be rotated without invalidating
 * every live token at once.
 *
 * <p>Key rotation: the active secret signs new tokens and its {@code kid} is written into the header.
 * An optional previous secret is kept for verification only, so tokens signed just before a rotation
 * keep validating until they expire. Verification selects the key named by the token's {@code kid}.
 */
@Service
public class JwtTokenService {

    private static final Logger LOGGER = LoggerFactory.getLogger(JwtTokenService.class);
    private static final int MINIMUM_SECRET_LENGTH = 32;
    private static final String ACTIVE_KID = "active";
    private static final String PREVIOUS_KID = "previous";

    private final Map<String, SecretKey> verificationKeys = new LinkedHashMap<>();
    private final SecretKey signingKey;
    private final String activeKid;
    private final long expirationInMs;
    private final String issuer;
    private final String audience;
    private SystemConfigService systemConfigService;

    @Autowired
    public JwtTokenService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.expiration-ms:900000}") long expirationInMs,
            @Value("${jwt.previous-secret:}") String previousSecret,
            @Value("${jwt.issuer:none-erp}") String issuer,
            @Value("${jwt.audience:none-erp-api}") String audience) {
        if (secret == null || secret.length() < MINIMUM_SECRET_LENGTH) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 characters");
        }
        if (expirationInMs <= 0) {
            throw new IllegalStateException("JWT expiration must be positive");
        }
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.activeKid = ACTIVE_KID;
        this.expirationInMs = expirationInMs;
        this.issuer = issuer;
        this.audience = audience;

        this.verificationKeys.put(ACTIVE_KID, this.signingKey);
        if (previousSecret != null && previousSecret.length() >= MINIMUM_SECRET_LENGTH) {
            this.verificationKeys.put(PREVIOUS_KID,
                    Keys.hmacShaKeyFor(previousSecret.getBytes(StandardCharsets.UTF_8)));
        }
    }

    /** Convenience constructor for tests and simple deployments: single key, default issuer/audience. */
    public JwtTokenService(String secret, long expirationInMs) {
        this(secret, expirationInMs, "", "none-erp", "none-erp-api");
    }

    /**
     * Database override for the token lifespan (item 54). Optional so direct constructions in
     * tests keep working with the configured value.
     */
    @Autowired(required = false)
    public void setSystemConfigService(SystemConfigService systemConfigService) {
        this.systemConfigService = systemConfigService;
    }

    private long effectiveExpirationInMs() {
        return systemConfigService == null
                ? expirationInMs
                : systemConfigService.getLong("jwt.access-token.expiration-ms", expirationInMs);
    }

    public String generateAccessToken(
            Long userId,
            Long organizationId,
            String username,
            List<String> roles,
            List<String> permissions,
            Optional<Long> storeId) {
        return generateAccessToken(userId, organizationId, username, roles, permissions, storeId, null);
    }

    /**
     * Full form that also binds the access token to the refresh session ({@code sid} claim) it was
     * minted alongside. The session id lets the session-management endpoints flag the caller's
     * current session and lets the denylist reject tokens of a revoked session immediately.
     */
    public String generateAccessToken(
            Long userId,
            Long organizationId,
            String username,
            List<String> roles,
            List<String> permissions,
            Optional<Long> storeId,
            Long sessionId) {
        Date issuedAt = new Date();
        Date expiresAt = new Date(issuedAt.getTime() + effectiveExpirationInMs());

        return Jwts.builder()
                .header().keyId(activeKid).and()
                .id(UUID.randomUUID().toString())
                .issuer(issuer)
                .audience().add(audience).and()
                .subject(username)
                .claim("userId", userId)
                .claim("organizationId", organizationId)
                .claim("roles", roles)
                .claim("storeId", storeId == null ? null : storeId.orElse(null))
                .claim("sid", sessionId)
                .issuedAt(issuedAt)
                .expiration(expiresAt)
                .signWith(signingKey)
                .compact();
    }

    public String generateAccessToken(
            Long userId,
            Long organizationId,
            String username,
            List<String> roles,
            List<String> permissions) {
        return generateAccessToken(userId, organizationId, username, roles, permissions, Optional.empty());
    }

    public boolean validateToken(String token) {
        try {
            parse(token);
            return true;
        } catch (JwtException | IllegalArgumentException exception) {
            LOGGER.debug("JWT validation failed: {}", exception.getMessage());
            return false;
        }
    }

    public Claims extractAllClaims(String token) {
        return parse(token).getPayload();
    }

    public String extractTokenId(String token) {
        return extractAllClaims(token).getId();
    }

    public String extractUsername(String token) {
        return extractAllClaims(token).getSubject();
    }

    public Long extractUserId(String token) {
        Number userId = extractAllClaims(token).get("userId", Number.class);
        return userId == null ? null : userId.longValue();
    }

    public Long extractOrganizationId(String token) {
        Number organizationId = extractAllClaims(token).get("organizationId", Number.class);
        return organizationId == null ? null : organizationId.longValue();
    }

    /** Refresh-session id the token was minted with ({@code sid} claim); null for legacy tokens. */
    public Long extractSessionId(String token) {
        Number sessionId = extractAllClaims(token).get("sid", Number.class);
        return sessionId == null ? null : sessionId.longValue();
    }

    @SuppressWarnings("unchecked")
    public List<String> extractRoles(String token) {
        return extractAllClaims(token).get("roles", List.class);
    }

    public long getExpirationInSeconds() {
        return effectiveExpirationInMs() / 1000;
    }

    /** Full lifetime of an issued access token in milliseconds; used to TTL denylist entries. */
    public long getExpirationInMs() {
        return effectiveExpirationInMs();
    }

    /**
     * Parses and fully validates a token: signature, issuer, and audience. During a rotation two
     * signing secrets are trusted at once (the active one and the previous verify-only one), so the
     * token is checked against each known key until one produces a valid signature. The issuer and
     * audience are always required, so the assertions live in exactly one place. A token that no key
     * can verify — or whose issuer/audience does not match — is rejected.
     */
    private io.jsonwebtoken.Jws<Claims> parse(String token) {
        JwtException lastFailure = null;
        for (SecretKey key : verificationKeys.values()) {
            try {
                return Jwts.parser()
                        .verifyWith(key)
                        .requireIssuer(issuer)
                        .requireAudience(audience)
                        .build()
                        .parseSignedClaims(token);
            } catch (io.jsonwebtoken.security.SignatureException signatureMismatch) {
                // Wrong key during rotation: try the next trusted key before giving up.
                lastFailure = signatureMismatch;
            }
        }
        throw lastFailure != null ? lastFailure : new JwtException("Token could not be verified by any known key");
    }
}
