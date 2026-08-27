package com.none.erp.shared.infrastructure.security;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtTokenServiceTest {

    private static final String SECRET = "test-secret-that-is-at-least-32-characters-long";

    @Test
    void generatedTokenRoundTripsIdentityClaims() {
        JwtTokenService service = new JwtTokenService(SECRET, 900_000L);

        String token = service.generateAccessToken(
                7L,
                42L,
                "cashier@example.com",
                List.of("CASHIER"),
                List.of("sales:create"),null);

        assertThat(service.validateToken(token)).isTrue();
        assertThat(service.extractUsername(token)).isEqualTo("cashier@example.com");
        assertThat(service.extractUserId(token)).isEqualTo(7L);
        assertThat(service.extractOrganizationId(token)).isEqualTo(42L);
        assertThat(service.extractRoles(token)).containsExactly("CASHIER");
    }

    @Test
    void invalidTokenIsRejectedWithoutThrowing() {
        JwtTokenService service = new JwtTokenService(SECRET, 900_000L);

        assertThat(service.validateToken("not-a-jwt")).isFalse();
    }

    @Test
    void rejectsWeakSecretAndNonPositiveExpiration() {
        assertThatThrownBy(() -> new JwtTokenService("short", 900_000L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 32 characters");
        assertThatThrownBy(() -> new JwtTokenService(SECRET, 0L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("expiration must be positive");
    }
}
