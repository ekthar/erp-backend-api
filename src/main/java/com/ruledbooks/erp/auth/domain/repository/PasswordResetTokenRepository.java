package com.ruledbooks.erp.auth.domain.repository;

import com.ruledbooks.erp.auth.domain.model.PasswordResetToken;
import java.util.Optional;

public interface PasswordResetTokenRepository {
    Optional<PasswordResetToken> findByTokenHashAndUsedFalse(String tokenHash);
}