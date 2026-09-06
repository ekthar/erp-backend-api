package com.none.erp.user.application.service;

import com.none.erp.user.contract.UserProvisioningContract;
import com.none.erp.user.infrastructure.persistence.jooq.JooqUserProvisioningRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Default implementation of the cross-module user provisioning contract. Encodes the raw
 * password with the application-wide {@link PasswordEncoder} (bcrypt, same bean as
 * {@link UserService}) and creates an active user in the explicit target organization.
 */
@Service
public class UserProvisioningContractImpl implements UserProvisioningContract {

    private final JooqUserProvisioningRepository repository;
    private final PasswordEncoder passwordEncoder;

    public UserProvisioningContractImpl(JooqUserProvisioningRepository repository,
                                        PasswordEncoder passwordEncoder) {
        this.repository = repository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public Long provisionAdminUser(Long organizationId, String username, String email,
                                   String fullName, String rawPassword, Long primaryStoreId) {
        if (repository.existsUsername(username)) {
            throw new IllegalArgumentException("Username already exists: " + username);
        }
        long userId = repository.insertUser(
                organizationId,
                username,
                email,
                passwordEncoder.encode(rawPassword),
                fullName != null && !fullName.isBlank() ? fullName : username
        );
        repository.linkPrimaryStore(userId, primaryStoreId);
        return userId;
    }
}
