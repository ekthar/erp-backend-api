package com.none.erp.auth.domain.repository;

import com.none.erp.auth.domain.model.PasswordResetToken;

import java.time.OffsetDateTime;
import java.util.Optional;

public interface PasswordResetTokenRepository {
    void invalidateActiveForUser(Long userId, OffsetDateTime now);

    PasswordResetToken create(Long userId, String tokenHash, OffsetDateTime expiryDate, OffsetDateTime createdAt);

    Optional<PasswordResetToken> findByTokenHashAndUsedFalse(String tokenHash);

    boolean consumeIfValid(Long tokenId, OffsetDateTime now);

    long countCreatedSince(Long userId, OffsetDateTime since);
}
