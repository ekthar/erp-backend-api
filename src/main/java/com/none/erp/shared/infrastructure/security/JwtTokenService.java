package com.none.erp.shared.infrastructure.security;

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
import java.util.List;
import java.util.Optional;

@Service
public class JwtTokenService {

    private static final Logger LOGGER = LoggerFactory.getLogger(JwtTokenService.class);
    private static final int MINIMUM_SECRET_LENGTH = 32;

    private final SecretKey key;
    private final long expirationInMs;

    @Autowired
    public JwtTokenService(
            @Value("${jwt.secret}") String secret,
            @Value("${jwt.expiration-ms:900000}") long expirationInMs) {
        if (secret == null || secret.length() < MINIMUM_SECRET_LENGTH) {
            throw new IllegalStateException("JWT_SECRET must contain at least 32 characters");
        }
        if (expirationInMs <= 0) {
            throw new IllegalStateException("JWT expiration must be positive");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expirationInMs = expirationInMs;
    }

    public String generateAccessToken(
            Long userId,
            Long organizationId,
            String username,
            List<String> roles,
            List<String> permissions,
            Optional<Long> storeId) {
        Date issuedAt = new Date();
        Date expiresAt = new Date(issuedAt.getTime() + expirationInMs);

        return Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .claim("organizationId", organizationId)
                .claim("roles", roles)
                .claim("storeId", storeId == null ? null : storeId.orElse(null))
                .issuedAt(issuedAt)
                .expiration(expiresAt)
                .signWith(key)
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
            Jwts.parser()
                    .verifyWith(key)
                    .build()
                    .parseSignedClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException exception) {
            LOGGER.debug("JWT validation failed: {}", exception.getMessage());
            return false;
        }
    }

    public Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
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

    @SuppressWarnings("unchecked")
    public List<String> extractRoles(String token) {
        return extractAllClaims(token).get("roles", List.class);
    }

    public long getExpirationInSeconds() {
        return expirationInMs / 1000;
    }
}
