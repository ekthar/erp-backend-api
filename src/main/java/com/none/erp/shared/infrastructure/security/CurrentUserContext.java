package com.none.erp.shared.infrastructure.security;

import com.none.erp.shared.infrastructure.constant.SecurityConstants;

import java.util.List;
import java.util.Optional;

public final class CurrentUserContext {

    private static final ThreadLocal<Long> CURRENT_USER_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> CURRENT_ORGANIZATION_ID = new ThreadLocal<>();
    private static final ThreadLocal<List<String>> CURRENT_ROLE_CODES = new ThreadLocal<>();
    private static final ThreadLocal<Long> CURRENT_ACTIVE_STORE_ID = new ThreadLocal<>();
    private static final ThreadLocal<Long> CURRENT_SESSION_ID = new ThreadLocal<>();

    private CurrentUserContext() {
    }

    public static void set(Long userId, Long organizationId) {
        set(userId, organizationId, List.of(), null);
    }

    public static void set(Long userId, Long organizationId, List<String> roleCodes) {
        set(userId, organizationId, roleCodes, null);
    }

    public static void set(Long userId, Long organizationId, List<String> roleCodes, Long activeStoreId) {
        CURRENT_USER_ID.set(userId);
        CURRENT_ORGANIZATION_ID.set(organizationId);
        CURRENT_ROLE_CODES.set(roleCodes == null ? List.of() : List.copyOf(roleCodes));
        CURRENT_ACTIVE_STORE_ID.set(activeStoreId);
    }

    public static Optional<Long> getCurrentUserId() {
        return Optional.ofNullable(CURRENT_USER_ID.get());
    }

    public static Optional<Long> getCurrentOrganizationId() {
        return Optional.ofNullable(CURRENT_ORGANIZATION_ID.get());
    }

    public static Optional<Long> getCurrentActiveStoreId() {
        return Optional.ofNullable(CURRENT_ACTIVE_STORE_ID.get());
    }

    /**
     * Session id ({@code sid} claim) of the refresh session the presented access token was
     * minted alongside. Empty for tokens issued before the claim existed; used by the
     * session-management endpoints to flag/keep the caller's current session.
     */
    public static void setCurrentSessionId(Long sessionId) {
        CURRENT_SESSION_ID.set(sessionId);
    }

    public static Optional<Long> getCurrentSessionId() {
        return Optional.ofNullable(CURRENT_SESSION_ID.get());
    }

    /**
     * Immutable copy of the current thread's security context. Used by flows that must
     * temporarily act as another user (for example public tenant provisioning) and then
     * restore the caller's context, including role codes.
     */
    public record Snapshot(Long userId, Long organizationId, List<String> roleCodes,
                           Long activeStoreId, Long sessionId) {
    }

    public static Snapshot snapshot() {
        List<String> roles = CURRENT_ROLE_CODES.get();
        return new Snapshot(
                CURRENT_USER_ID.get(),
                CURRENT_ORGANIZATION_ID.get(),
                roles == null ? List.of() : List.copyOf(roles),
                CURRENT_ACTIVE_STORE_ID.get(),
                CURRENT_SESSION_ID.get()
        );
    }

    public static void restore(Snapshot snapshot) {
        clear();
        if (snapshot == null) {
            return;
        }
        set(snapshot.userId(), snapshot.organizationId(), snapshot.roleCodes(), snapshot.activeStoreId());
        if (snapshot.sessionId() != null) {
            setCurrentSessionId(snapshot.sessionId());
        }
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

    /**
     * Resolves the target store ID for write operations. Regular users are forced to use
     * their active store context; super admins or org admins can explicitly override the target store.
     */
    public static Long resolveWriteStoreId(Long targetStoreId) {
        Optional<Long> activeStore = getCurrentActiveStoreId();
        if (activeStore.isPresent()) {
            return activeStore.get();
        }
        // Fallback for OrgAdmins / SuperAdmins who operate outside a specific store context
        if (targetStoreId != null) {
            return targetStoreId;
        }
        throw new IllegalArgumentException(
                "Target store ID must be provided when operating outside an active store context."
        );
    }

    public static void clear() {
        CURRENT_USER_ID.remove();
        CURRENT_ORGANIZATION_ID.remove();
        CURRENT_ROLE_CODES.remove();
        CURRENT_ACTIVE_STORE_ID.remove();
        CURRENT_SESSION_ID.remove();
    }
}
