package com.none.erp.auth.domain.repository;

import com.none.erp.auth.domain.model.PasswordResetToken;
import java.util.Optional;

public interface PasswordResetTokenRepository {
    Optional<PasswordResetToken> findByTokenHashAndUsedFalse(String tokenHash);
}