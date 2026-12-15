package com.none.erp.shared.infrastructure.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final Logger LOGGER = LoggerFactory.getLogger(JwtAuthenticationFilter.class);
    private static final String BEARER_PREFIX = "Bearer ";

    private final JwtTokenService jwtTokenService;
    private final UserPermissionCacheService permissionCacheService;
    private final TokenDenylistService tokenDenylistService;
    private final HandlerExceptionResolver exceptionResolver;

    public JwtAuthenticationFilter(
            JwtTokenService jwtTokenService,
            UserPermissionCacheService permissionCacheService,
            TokenDenylistService tokenDenylistService,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
        this.jwtTokenService = jwtTokenService;
        this.permissionCacheService = permissionCacheService;
        this.tokenDenylistService = tokenDenylistService;
        this.exceptionResolver = exceptionResolver;
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {
        CurrentUserContext.clear();

        String authorization = request.getHeader("Authorization");
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = authorization.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            if (jwtTokenService.validateToken(token) && !isRevoked(token)) {
                authenticate(request, token);
            }
            filterChain.doFilter(request, response);
        } catch (Exception exception) {
            LOGGER.debug("JWT authentication failed for request {} {}", request.getMethod(), request.getRequestURI());
            exceptionResolver.resolveException(request, response, null, exception);
        } finally {
            CurrentUserContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    /**
     * Rejects revoked tokens. Checks both granularities: the per-token {@code jti} list and the
     * subject-level list used by force logout (refresh-token rows do not record the access-token
     * {@code jti}, so a forced logout can only denylist the user as a whole). Only called after
     * {@link JwtTokenService#validateToken(String)} has succeeded, so parsing cannot fail here.
     */
    private boolean isRevoked(String token) {
        Claims claims = jwtTokenService.extractAllClaims(token);
        if (tokenDenylistService.isUserRevoked(claimAsLong(claims, "userId"))) {
            return true;
        }
        // Session-level list: a session revoked via the session-management endpoints
        // denylists the sid its outstanding access tokens were minted with.
        Long sessionId = claimAsLong(claims, "sid");
        if (sessionId != null && tokenDenylistService.isSessionRevoked(sessionId)) {
            return true;
        }
        return tokenDenylistService.isRevoked(claims.getId());
    }

    private void authenticate(HttpServletRequest request, String token) {
        Claims claims = jwtTokenService.extractAllClaims(token);
        String username = claims.getSubject();
        Long userId = claimAsLong(claims, "userId");
        Long organizationId = claimAsLong(claims, "organizationId");
        List<String> roleCodes = claimAsStrings(claims.get("roles"));
        Long storeId = claimAsLong(claims, "storeId");
        CurrentUserContext.set(userId, organizationId, roleCodes, storeId);
        CurrentUserContext.setCurrentSessionId(claimAsLong(claims, "sid"));

        if (username == null || SecurityContextHolder.getContext().getAuthentication() != null) {
            return;
        }

        List<SimpleGrantedAuthority> authorities = permissionCacheService
                .getUserPermissions(organizationId, userId)
                .stream()
                .filter(Objects::nonNull)
                .map(SimpleGrantedAuthority::new)
                .toList();
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(username, null, authorities);
        authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
        SecurityContextHolder.getContext().setAuthentication(authentication);
    }

    private Long claimAsLong(Claims claims, String name) {
        Object value = claims.get(name);
        if (value instanceof Number number) {
            return number.longValue();
        }
        if (value instanceof String text && !text.isBlank()) {
            return Long.valueOf(text);
        }
        return null;
    }

    private List<String> claimAsStrings(Object value) {
        if (!(value instanceof List<?> values)) {
            return List.of();
        }
        return values.stream()
                .filter(Objects::nonNull)
                .map(Object::toString)
                .filter(valueText -> !valueText.isBlank())
                .toList();
    }
}
