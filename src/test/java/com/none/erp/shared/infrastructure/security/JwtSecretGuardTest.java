package com.none.erp.shared.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtSecretGuardTest {

    @Test
    void refusesKnownDefaultSecretUnderProdProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        environment.setProperty("jwt.secret", "dev-only-secret-key-minimum-32-characters-long-for-ci");
        assertThrows(IllegalStateException.class, () -> new JwtSecretGuard(environment).afterPropertiesSet());
    }

    @Test
    void refusesMissingSecretUnderProductionProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("production");
        assertThrows(IllegalStateException.class, () -> new JwtSecretGuard(environment).afterPropertiesSet());
    }

    @Test
    void allowsRealSecretUnderProdProfile() {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles("prod");
        environment.setProperty("jwt.secret", "a".repeat(48));
        assertDoesNotThrow(() -> new JwtSecretGuard(environment).afterPropertiesSet());
    }

    @Test
    void allowsDefaultSecretOutsideProdProfiles() {
        MockEnvironment environment = new MockEnvironment();
        environment.setProperty("jwt.secret", "dev-only-secret-key-minimum-32-characters-long");
        assertDoesNotThrow(() -> new JwtSecretGuard(environment).afterPropertiesSet());
    }
}
