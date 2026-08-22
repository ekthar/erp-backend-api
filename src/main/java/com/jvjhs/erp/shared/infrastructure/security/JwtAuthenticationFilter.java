package com.jvjhs.erp.shared.infrastructure.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;
    private final UserPermissionCacheService permissionCacheService;
    private final HandlerExceptionResolver resolver;

    public JwtAuthenticationFilter(JwtTokenService jwtTokenService,
                                   UserPermissionCacheService permissionCacheService,
                                   @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.jwtTokenService = jwtTokenService;
        this.permissionCacheService = permissionCacheService;
        this.resolver = resolver;
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {

        final String authHeader = request.getHeader("Authorization");
        System.out.println("1. AUTH HEADER: " + authHeader);
        if (authHeader == null || !authHeader.startsWith("Bearer ")) {
            System.out.println("FAILED AT STEP 1: Missing or invalid Bearer header");
            filterChain.doFilter(request, response);
            return;
        }

        final String token = authHeader.substring(7);
        System.out.println("2. TOKEN EXTRACTED: " + token);

        try {
            if (jwtTokenService.validateToken(token)) {
                Claims claims = jwtTokenService.extractAllClaims(token);
                String username = claims.getSubject();
                Long userId = claims.get("userId", Long.class);
                Long orgId = claims.get("organizationId", Long.class);
                List<String> roles = claims.get("roles", List.class);
                System.out.println(roles);
//                permissionCacheService.evictUserPermissions(orgId, userId);
                // 1. Populate ThreadLocal context
                CurrentUserContext.set(userId, orgId, roles);

                if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                    List<String> permissions = permissionCacheService.getUserPermissions(orgId, userId);

                    List<SimpleGrantedAuthority> authorities = permissions.stream()
                            .map(SimpleGrantedAuthority::new)
                            .toList();

                    UsernamePasswordAuthenticationToken authToken = new UsernamePasswordAuthenticationToken(
                            username, null, authorities
                    );
                    authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));

                    SecurityContextHolder.getContext().setAuthentication(authToken);
                }
            }

            filterChain.doFilter(request, response);
        } catch (Exception ex) {
            resolver.resolveException(request, response, null, ex);
        } finally {
            // 2. Prevent ThreadLocal memory leaks across requests
            CurrentUserContext.clear();
        }
    }
}