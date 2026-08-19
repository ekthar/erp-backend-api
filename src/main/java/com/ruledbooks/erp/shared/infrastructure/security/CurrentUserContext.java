package com.ruledbooks.erp.shared.infrastructure.security;

import java.util.Optional;

public class CurrentUserContext {
    private static final ThreadLocal<Long> CURRENT_USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> CURRENT_ORG_ID = new ThreadLocal<>();

    public static void set(Long userId, Long orgId) {
        CURRENT_USER_ID.set(userId);
        CURRENT_ORG_ID.set(orgId);
    }

    public static Optional<Long> getCurrentUserId() {
        return Optional.ofNullable(CURRENT_USER_ID.get());
    }

    public static Optional<Long> getCurrentOrganizationId() {
        return Optional.ofNullable(CURRENT_ORG_ID.get());
    }

    public static void clear() {
        CURRENT_USER_ID.remove();
        CURRENT_ORG_ID.remove();
    }
}