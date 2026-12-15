package com.none.erp.auth.domain.repository;

import com.none.erp.auth.domain.model.TwoFactorSettings;

import java.util.Optional;

/**
 * Port for persisting per-user two-factor settings. Every query is organization-scoped to
 * preserve tenant isolation.
 */
public interface TwoFactorSettingsRepository {

    Optional<TwoFactorSettings> findByUserIdAndOrganizationId(Long userId, Long organizationId);

    TwoFactorSettings save(TwoFactorSettings settings);
}
