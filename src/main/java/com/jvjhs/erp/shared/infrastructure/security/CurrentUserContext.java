package com.jvjhs.erp.shared.infrastructure.security;

import com.jvjhs.erp.shared.infrastructure.constant.SecurityConstants;

import java.util.List;
import java.util.Optional;

public final class CurrentUserContext {

    private static final ThreadLocal<Long> CURRENT_USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> CURRENT_ORGANIZATION_ID = new ThreadLocal<>();
    private static final ThreadLocal<List<String>> CURRENT_ROLE_CODES = new ThreadLocal<>();

    private CurrentUserContext() {
    }

    public static void set(Long userId, Long organizationId) {
        set(userId, organizationId, List.of());
    }

    public static void set(Long userId, Long organizationId, List<String> roleCodes) {
        CURRENT_USER_ID.set(userId);
        CURRENT_ORGANIZATION_ID.set(organizationId);
        CURRENT_ROLE_CODES.set(roleCodes == null ? List.of() : List.copyOf(roleCodes));
    }

    public static Optional<Long> getCurrentUserId() {
        return Optional.ofNullable(CURRENT_USER_ID.get());
    }

    public static Optional<Long> getCurrentOrganizationId() {
        return Optional.ofNullable(CURRENT_ORGANIZATION_ID.get());
    }

    public static boolean isSuperAdmin() {
        List<String> roles = CURRENT_ROLE_CODES.get();
        return roles != null && roles.contains(SecurityConstants.ROLE_SUPER_ADMIN);
    }

    /**
     * Returns the tenant used for read and search operations. A super administrator
     * may intentionally operate across tenants, while regular users remain scoped
     * to the organization in their authenticated context.
     */
    public static Long getEffectiveOrganizationId() {
        if (isSuperAdmin()) {
            return null;
        }
        return getCurrentOrganizationId().orElse(null);
    }

    /**
     * Resolves the organization for a write operation. A regular user cannot
     * override the authenticated organization; a super administrator must supply
     * an explicit target when operating outside the current context.
     */
    public static Long resolveWriteOrganizationId(Long targetOrganizationId) {
        Long organizationId = getEffectiveOrganizationId();
        if (organizationId == null) {
            organizationId = targetOrganizationId;
        }
        if (organizationId == null) {
            throw new IllegalArgumentException(
                    "Target organization ID must be provided for superadmin write operations."
            );
        }
        return organizationId;
    }

    public static void clear() {
        CURRENT_USER_ID.remove();
        CURRENT_ORGANIZATION_ID.remove();
        CURRENT_ROLE_CODES.remove();
    }
}
