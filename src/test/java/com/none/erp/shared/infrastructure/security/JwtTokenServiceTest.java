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

    @Test
    void issuedTokenCarriesUniqueTokenId() {
        JwtTokenService service = new JwtTokenService(SECRET, 900_000L);

        String first = service.generateAccessToken(7L, 42L, "u", List.of("R"), List.of(), null);
        String second = service.generateAccessToken(7L, 42L, "u", List.of("R"), List.of(), null);

        assertThat(service.extractTokenId(first)).isNotBlank();
        assertThat(service.extractTokenId(first)).isNotEqualTo(service.extractTokenId(second));
    }

    @Test
    void tokenFromAnotherIssuerOrAudienceIsRejected() {
        JwtTokenService issuer = new JwtTokenService(SECRET, 900_000L, "", "issuer-a", "aud-a");
        JwtTokenService validator = new JwtTokenService(SECRET, 900_000L, "", "issuer-b", "aud-b");

        String token = issuer.generateAccessToken(7L, 42L, "u", List.of("R"), List.of(), null);

        // Same signing key, but issuer and audience do not match the validator's required values.
        assertThat(validator.validateToken(token)).isFalse();
    }

    @Test
    void tokenSignedByPreviousKeyStillValidatesAfterRotation() {
        String oldSecret = "previous-secret-that-is-at-least-32-characters";
        String newSecret = "current-secret-that-is-at-least-32-characters!!";

        // Before rotation the old secret was active and signed this token.
        JwtTokenService beforeRotation = new JwtTokenService(oldSecret, 900_000L);
        String token = beforeRotation.generateAccessToken(7L, 42L, "u", List.of("R"), List.of(), null);

        // After rotation the new secret is active and the old one is kept for verification only.
        JwtTokenService afterRotation = new JwtTokenService(newSecret, 900_000L, oldSecret, "none-erp", "none-erp-api");
        assertThat(afterRotation.validateToken(token)).isTrue();
        assertThat(afterRotation.extractUserId(token)).isEqualTo(7L);
    }

    @Test
    void tokenSignedByAnUnknownKeyIsRejected() {
        String strangerSecret = "stranger-secret-that-is-at-least-32-characters!";
        JwtTokenService stranger = new JwtTokenService(strangerSecret, 900_000L);
        String token = stranger.generateAccessToken(7L, 42L, "u", List.of("R"), List.of(), null);

        JwtTokenService validator = new JwtTokenService(SECRET, 900_000L);
        assertThat(validator.validateToken(token)).isFalse();
    }
}
