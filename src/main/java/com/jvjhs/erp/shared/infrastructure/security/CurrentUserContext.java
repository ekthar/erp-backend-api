package com.jvjhs.erp.shared.infrastructure.security;

<<<<<<< HEAD
import com.jvjhs.erp.shared.infrastructure.constant.SecurityConstants;

import java.util.Optional;
import java.util.List;
=======
import java.util.Optional;
>>>>>>> feat/epic-08-pricing-promotions

public class CurrentUserContext {
    private static final ThreadLocal<Long> CURRENT_USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> CURRENT_ORG_ID = new ThreadLocal<>();
<<<<<<< HEAD
    private static final ThreadLocal<List<String>> CURRENT_ROLE_CODES = new ThreadLocal<>();

    public static void set(Long userId, Long orgId, List<String> roles) {
        CURRENT_USER_ID.set(userId);
        CURRENT_ORG_ID.set(orgId);
        CURRENT_ROLE_CODES.set(roles);
=======

    public static void set(Long userId, Long orgId) {
        CURRENT_USER_ID.set(userId);
        CURRENT_ORG_ID.set(orgId);
>>>>>>> feat/epic-08-pricing-promotions
    }

    public static Optional<Long> getCurrentUserId() {
        return Optional.ofNullable(CURRENT_USER_ID.get());
    }

    public static Optional<Long> getCurrentOrganizationId() {
        return Optional.ofNullable(CURRENT_ORG_ID.get());
    }

<<<<<<< HEAD
    public static boolean isSuperAdmin() {
        List<String> roles = CURRENT_ROLE_CODES.get();
        return roles != null && roles.contains(SecurityConstants.ROLE_SUPER_ADMIN);
    }

    /**
     * Resolves tenant ID for read/search scoping.
     * Returns null for Superadmins (to bypass filtering and search across all orgs),
     * or the user's explicit organizationId for non-superadmin users.
     */
    public static Long getEffectiveOrganizationId() {
        if (isSuperAdmin()) {
            return null;
        }
        return getCurrentOrganizationId().orElse(null);
    }

    /**
     * Resolves the target organization ID for WRITE operations (Create/Update).
     * <p>
     * - Regular users are strictly bound to their session organizationId.
     * - Superadmins fall back to the provided targetOrganizationId (e.g., from X-Target-Organization-Id header or payload).
     *
     * @param targetOrganizationId Optional tenant ID passed for Superadmin overrides
     * @return Resolved organization ID
     */
    public static Long resolveWriteOrganizationId(Long targetOrganizationId) {
        Long organizationId = getEffectiveOrganizationId();
        if (organizationId == null) {
            organizationId = targetOrganizationId;
        }

        if (organizationId == null) {
            throw new IllegalArgumentException("Target organization ID must be provided for superadmin write operations.");
        }

        return organizationId;
    }

    public static void clear() {
        CURRENT_USER_ID.remove();
        CURRENT_ORG_ID.remove();
        CURRENT_ROLE_CODES.remove();
=======
    public static void clear() {
        CURRENT_USER_ID.remove();
        CURRENT_ORG_ID.remove();
>>>>>>> feat/epic-08-pricing-promotions
    }
}