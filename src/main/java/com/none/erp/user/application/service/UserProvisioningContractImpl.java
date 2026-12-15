package com.none.erp.user.application.service;

import com.none.erp.user.contract.UserProvisioningContract;
import com.none.erp.user.infrastructure.persistence.jooq.JooqUserProvisioningRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

/**
 * Default implementation of the cross-module user provisioning contract. Encodes the raw
 * password with the application-wide {@link PasswordEncoder} (bcrypt, same bean as
 * {@link UserService}) and creates an active user in the explicit target organization.
 */
@Service
public class UserProvisioningContractImpl implements UserProvisioningContract {

    private static final String INTERNAL_EMAIL_DOMAIN = "system.internal";

    private final JooqUserProvisioningRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UserProvisioningContractImpl(JooqUserProvisioningRepository repository,
                                        PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public boolean existsByEmail(String email) {
        return email != null && !email.isBlank() && repository.existsEmail(normalizeEmail(email));
    }

    @Override
    public boolean existsByUsername(String username) {
        return username != null && !username.isBlank() && repository.existsUsername(username);
    }

    @Override
    public Optional<Long> findPlatformActorId() {
        return repository.findPlatformActorId();
    }

    @Override
    @Transactional
    public Long provisionAdminUser(Long organizationId, String username, String email,
                                   String fullName, String rawPassword, Long primaryStoreId) {
        if (repository.existsUsername(username)) {
            throw new IllegalArgumentException("Username already exists: " + username);
        }
        String normalizedEmail = normalizeEmail(email);
        if (normalizedEmail == null) {
            // users.email is NOT NULL. Internal onboarding may omit it, so keep the V10
            // convention of a deterministic non-routable placeholder.
            normalizedEmail = username.toLowerCase(Locale.ROOT) + "@" + INTERNAL_EMAIL_DOMAIN;
        }
        if (repository.existsEmail(normalizedEmail)) {
            throw new IllegalArgumentException("Email already exists: " + normalizedEmail);
        }
        long userId = repository.insertUser(
                organizationId,
                username,
                normalizedEmail,
                passwordEncoder.encode(rawPassword),
                fullName != null && !fullName.isBlank() ? fullName : username
        );
        repository.linkPrimaryStore(userId, primaryStoreId);
        return userId;
    }

    private String normalizeEmail(String email) {
        if (email == null || email.isBlank()) {
            return null;
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
