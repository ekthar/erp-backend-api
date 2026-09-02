package com.none.erp.shared.infrastructure.security;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.InitializingBean;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * Fail-fast startup guard: refuses to boot with a known development JWT secret
 * when a production profile is active. {@code application.properties} ships a
 * CI/dev-only fallback for {@code jwt.secret}; if a prod deployment forgets to
 * set {@code JWT_SECRET}, tokens would silently be signed with a publicly
 * known key. This guard turns that misconfiguration into an immediate,
 * obvious startup failure instead.
 */
@Component
public class JwtSecretGuard implements InitializingBean {

    private static final Logger LOGGER = LoggerFactory.getLogger(JwtSecretGuard.class);

    /** Profiles that are treated as production for this check. */
    static final Set<String> PROD_PROFILES = Set.of("prod", "production");

    /** The dev fallbacks declared in application.properties / application-dev.properties. */
    static final Set<String> KNOWN_DEFAULT_SECRETS = Set.of(
            "dev-only-secret-key-minimum-32-characters-long-for-ci",
            "dev-only-secret-key-minimum-32-characters-long");

    private final Environment environment;

    public JwtSecretGuard(Environment environment) {
        this.environment = environment;
    }

    @Override
    public void afterPropertiesSet() {
        Set<String> active = Set.of(environment.getActiveProfiles());
        // Enforce when a production profile is active AND when no profile is set at all: a default
        // boot resolves jwt.secret from application.properties, whose committed fallback would
        // otherwise silently sign tokens with a publicly known key.
        boolean enforce = active.isEmpty() || active.stream().anyMatch(PROD_PROFILES::contains);
        if (!enforce) {
            return;
        }
        String secret = environment.getProperty("jwt.secret");
        if (secret == null || KNOWN_DEFAULT_SECRETS.contains(secret)) {
            throw new IllegalStateException(
                    "Refusing to start: no profile is set or a production profile is active, but jwt.secret is "
                            + "missing or a known development default. Configure JWT_SECRET through the deployment "
                            + "environment.");
        }
        LOGGER.info("JWT secret guard passed for active profile(s) {}", active);
    }
}
