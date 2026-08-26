package com.none.erp.auth.domain.repository;

public interface RefreshTokenRepository {
    void revokeAllForUser(Long userId);
}
