package com.none.erp.shared.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mock;

/**
 * Pure unit test (no Spring context, no DB/Redis): verifies the
 * {@link SecurityConfig#corsConfigurationSource()} bean wiring directly —
 * origin parsing from the comma-separated config key and the credential policy.
 */
class SecurityConfigCorsTest {

    private SecurityConfig securityConfig(String allowedOrigins) {
        return new SecurityConfig(
                mock(JwtAuthenticationFilter.class),
                mock(CustomAuthenticationEntryPoint.class),
                allowedOrigins);
    }

    @Test
    void exposesCorsConfigurationSourceWithParsedOrigins() {
        CorsConfigurationSource source =
                securityConfig("http://localhost:3000, https://app.example.com").corsConfigurationSource();

        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/things"));
        assertNotNull(cors);
        assertEquals(List.of("http://localhost:3000", "https://app.example.com"), cors.getAllowedOrigins());
    }

    @Test
    void dropsBlankEntriesFromTheOriginList() {
        CorsConfigurationSource source =
                securityConfig("https://a.example.com, , https://b.example.com").corsConfigurationSource();

        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/things"));
        assertNotNull(cors);
        assertEquals(List.of("https://a.example.com", "https://b.example.com"), cors.getAllowedOrigins());
    }

    @Test
    void neverAllowsCredentialsBecauseTheApiIsBearerAuthenticated() {
        CorsConfigurationSource source =
                securityConfig("http://localhost:3000").corsConfigurationSource();

        CorsConfiguration cors = source.getCorsConfiguration(new MockHttpServletRequest("GET", "/api/v1/things"));
        assertNotNull(cors);
        assertFalse(Boolean.TRUE.equals(cors.getAllowCredentials()));
    }
}
