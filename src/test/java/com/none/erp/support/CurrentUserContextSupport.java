package com.none.erp.support;

import com.none.erp.shared.infrastructure.constant.SecurityConstants;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;

import java.util.List;

/**
 * Centralizes the mandatory set/clear tenant-context pattern for unit tests.
 */
public final class CurrentUserContextSupport {

    private CurrentUserContextSupport() {
    }

    public static void asUser(Long userId, Long orgId) {
        CurrentUserContext.set(userId, orgId);
    }

    public static void asUserInStore(Long userId, Long orgId, Long activeStoreId) {
        CurrentUserContext.set(userId, orgId, List.of(), activeStoreId);
    }

    public static void asSuperAdmin(Long userId) {
        CurrentUserContext.set(userId, null, List.of(SecurityConstants.ROLE_SUPER_ADMIN));
    }

    public static void clear() {
        CurrentUserContext.clear();
    }
}
