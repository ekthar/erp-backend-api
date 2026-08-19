package com.ruledbooks.erp.shared.infrastructure.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

@Service
public class JwtTokenService {

    private final SecretKey key;
    private final long expirationInMs;

    public JwtTokenService(@Value("${jwt.secret:401b657120db07d4f4a2d1d115201740d12e624d7756f70a1e3e7f2238478d10}") String secret,
            @Value("${jwt.expiration-ms:86400000}") long expirationInMs) {
        System.out.println("SECRET:"+secret);
        System.out.println("EXPIRATION:"+expirationInMs);
        // Ensure key length is at least 32 bytes (256 bits) to prevent JJWT WeakKeyException
        String safeSecret = secret;
        if (safeSecret.length() < 32) {
            safeSecret = String.format("%-32s", safeSecret).replace(' ', '0');
        }

        this.key = Keys.hmacShaKeyFor(safeSecret.getBytes(StandardCharsets.UTF_8));
        this.expirationInMs = expirationInMs;
    }

    public String generateAccessToken(Long userId, Long organizationId, String username, List<String> roles, List<String> permission) {
        Date now = new Date();
        Date expiryDate = new Date(now.getTime() + expirationInMs);

        return Jwts.builder()
                .subject(username)
                .claim("userId", userId)
                .claim("organizationId", organizationId)
                .claim("roles", roles)
//                .claim("permissions", permission)
                .issuedAt(now)
                .expiration(expiryDate)
                .signWith(key)
                .compact();
    }

    public boolean validateToken(String token) {
//        try {
//            Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
//            return true;
//        } catch (JwtException | IllegalArgumentException e) {
//            System.out.println(e.getMessage());
//            return false;
//        }
        Jwts.parser().verifyWith(key).build().parseSignedClaims(token);
        return true;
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
        return userId != null ? userId.longValue() : null;
    }

    public Long extractOrganizationId(String token) {
        Number orgId = extractAllClaims(token).get("organizationId", Number.class);
        return orgId != null ? orgId.longValue() : null;
    }

    @SuppressWarnings("unchecked")
    public List<String> extractRoles(String token) {
        return extractAllClaims(token).get("roles", List.class);
    }

    public long getExpirationInSeconds() {
        return expirationInMs / 1000;
    }
}