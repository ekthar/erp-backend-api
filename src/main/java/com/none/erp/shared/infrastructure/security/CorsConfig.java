package com.none.erp.shared.infrastructure.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.Arrays;
import java.util.List;

/**
 * CORS for browser clients hosted on a different origin (e.g. the console on Vercel
 * while the API runs on a container host). Origins come from the environment:
 *
 * <pre>CORS_ALLOWED_ORIGINS=https://erp-console.vercel.app,http://localhost:3000</pre>
 *
 * Unset means no cross-origin access is permitted — same-origin deployments (the API
 * serving the built console) need no configuration.
 */
@Configuration
public class CorsConfig {

    @Bean
    public CorsConfigurationSource corsConfigurationSource(
            @Value("${cors.allowed-origins:}") String allowedOrigins) {
        CorsConfiguration configuration = new CorsConfiguration();
        if (allowedOrigins != null && !allowedOrigins.isBlank()) {
            configuration.setAllowedOrigins(Arrays.stream(allowedOrigins.split(","))
                    .map(String::trim)
                    .filter(origin -> !origin.isEmpty())
                    .toList());
            configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
            configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "X-Store-Id"));
            configuration.setExposedHeaders(List.of("Content-Disposition"));
            configuration.setMaxAge(3600L);
        }
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        // With no configured origins every request falls through unmatched: CORS headers
        // are simply never emitted, matching the previous same-origin-only behavior.
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
