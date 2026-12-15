package com.none.erp.user.contract;

import java.util.Optional;

/**
 * Cross-module port for admin-user provisioning, owned by the user module. The
 * organization onboarding flow depends on this contract instead of reaching into user
 * tables, keeping the users/user_stores writes inside the owning module (same boundary
 * pattern as the other *Contract ports).
 */
public interface UserProvisioningContract {

    /** Whether any user (in any organization) already uses this email, case-insensitively. */
    boolean existsByEmail(String email);

    /** Whether any user already uses this username (users.username is globally unique). */
    boolean existsByUsername(String username);

    /**
     * Id of the seeded platform super-admin, used as the audit actor when an
     * unauthenticated request provisions a new tenant. Empty when the deployment has not
     * seeded the platform account.
     */
    Optional<Long> findPlatformActorId();

    /**
     * Creates an active user in the target organization with a bcrypt-encoded password
     * (same {@code PasswordEncoder} bean as the regular user creation path) and links the
     * user to the given primary store. Role assignment is intentionally out of scope —
     * the orchestrator assigns the Organization Admin role through the auth module's
     * RoleProvisioningContract.
     *
     * @param organizationId the organization to provision (target org, not the caller's tenant)
     * @param username       globally unique username
     * @param email          optional email
     * @param fullName       display name
     * @param rawPassword    raw password; encoded here, never stored in clear
     * @param primaryStoreId optional primary store to link
     * @return the user id
     * @throws IllegalArgumentException when the username already exists (users.username is
     *                                  globally unique)
     */
    Long provisionAdminUser(Long organizationId, String username, String email,
                            String fullName, String rawPassword, Long primaryStoreId);
}
