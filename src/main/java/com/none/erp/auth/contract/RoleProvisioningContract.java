package com.none.erp.auth.contract;

import java.util.List;

/**
 * Cross-module port for system-role provisioning, owned by the auth module. The
 * organization onboarding flow depends on this contract instead of reaching into the
 * roles/permissions tables, keeping role and role-permission writes inside the owning
 * module (same boundary pattern as the other *Contract ports).
 */
public interface RoleProvisioningContract {

    String ORGANIZATION_ADMIN_ROLE = "Organization Admin";

    /**
     * Creates the system roles for a newly created organization (Organization Admin,
     * Store Manager, POS Cashier, Inventory Manager, Financial Accountant — is_system,
     * org-scoped) and assigns their standard permission codes with ORGANIZATION data scope.
     *
     * <p>Idempotent: role names that already exist for the organization are skipped.
     *
     * @param organizationId the organization to provision (target org, not the caller's tenant)
     * @return the names of roles that were newly created (empty when everything existed)
     */
    List<String> provisionSystemRoles(Long organizationId);

    /**
     * Assigns an existing role of the organization to a user. Used by onboarding to make
     * the provisioned admin user an Organization Admin. The assignment lives here (auth
     * module) rather than in the user module because the user module must not depend on
     * auth (auth already depends on user; a back edge would form a module cycle).
     *
     * @throws IllegalArgumentException when the role does not exist for the organization
     */
    void assignRoleToUser(Long organizationId, Long userId, String roleName);
}
