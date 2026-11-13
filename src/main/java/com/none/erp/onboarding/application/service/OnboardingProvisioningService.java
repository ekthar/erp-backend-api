package com.none.erp.onboarding.application.service;

import com.none.erp.accounting.contract.ChartOfAccountsProvisioningContract;
import com.none.erp.auth.contract.RoleProvisioningContract;
import com.none.erp.store.contract.StoreProvisioningContract;
import com.none.erp.user.contract.UserProvisioningContract;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Orchestrates the first-run provisioning of a newly created organization so it comes
 * out usable with no manual steps: standard chart of accounts, system roles with their
 * permission assignments, a first store/branch, and an Organization Admin user. Runs in
 * the SAME transaction as the organization insert, so any provisioning failure rolls
 * back the organization row.
 *
 * <p>All cross-module work goes through the owning modules' contract interfaces; this
 * service only sequences the calls and applies the onboarding defaults.
 */
@Service
public class OnboardingProvisioningService {

    /** Result of one onboarding run. {@code generatedPassword} is present only when the caller did not supply a password (one-time display). */
    public record OnboardingResult(
            int accountsSeeded,
            List<String> rolesCreated,
            Long storeId,
            String storeCode,
            Long adminUserId,
            String adminUsername,
            String generatedPassword
    ) {
    }

    private static final String DEFAULT_STORE_CODE = "MAIN";
    private static final String DEFAULT_ADMIN_SUFFIX = "-admin";
    private static final String DEFAULT_ADMIN_DISPLAY_NAME = "Organization Admin";
    private static final int GENERATED_PASSWORD_LENGTH = 16;
    private static final String PASSWORD_ALPHABET =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    private final ChartOfAccountsProvisioningContract chartOfAccountsProvisioningContract;
    private final RoleProvisioningContract roleProvisioningContract;
    private final StoreProvisioningContract storeProvisioningContract;
    private final UserProvisioningContract userProvisioningContract;
    private final SecureRandom secureRandom = new SecureRandom();

    public OnboardingProvisioningService(ChartOfAccountsProvisioningContract chartOfAccountsProvisioningContract,
                                         RoleProvisioningContract roleProvisioningContract,
                                         StoreProvisioningContract storeProvisioningContract,
                                         UserProvisioningContract userProvisioningContract) {
        this.chartOfAccountsProvisioningContract = chartOfAccountsProvisioningContract;
        this.roleProvisioningContract = roleProvisioningContract;
        this.storeProvisioningContract = storeProvisioningContract;
        this.userProvisioningContract = userProvisioningContract;
    }

    public OnboardingResult provision(Long organizationId,
                                      String organizationCode,
                                      String organizationName,
                                      String baseCurrency,
                                      String adminUsername,
                                      String adminEmail,
                                      String adminPassword,
                                      String storeCode,
                                      String storeName) {
        return provisionWithAdminProfile(
                organizationId, organizationCode, organizationName, baseCurrency,
                adminUsername, adminEmail, DEFAULT_ADMIN_DISPLAY_NAME, adminPassword,
                storeCode, storeName);
    }

    /**
     * Same provisioning sequence as {@link #provision}, with an explicit first-admin
     * display name. Public registration collects the person's real name; the internal
     * super-admin flow keeps the generic "Organization Admin" label.
     */
    public OnboardingResult provisionWithAdminProfile(Long organizationId,
                                                      String organizationCode,
                                                      String organizationName,
                                                      String baseCurrency,
                                                      String adminUsername,
                                                      String adminEmail,
                                                      String adminFullName,
                                                      String adminPassword,
                                                      String storeCode,
                                                      String storeName) {
        // 1. Standard chart of accounts (idempotent per organization).
        Map<String, Long> accounts =
                chartOfAccountsProvisioningContract.provisionBaseline(organizationId, baseCurrency);

        // 2. System roles with their permission assignments (idempotent per organization).
        List<String> rolesCreated = roleProvisioningContract.provisionSystemRoles(organizationId);

        // 3. First store/branch (defaults: MAIN / "<org name> - Main Branch").
        String effectiveStoreCode = hasText(storeCode) ? storeCode : DEFAULT_STORE_CODE;
        String effectiveStoreName = hasText(storeName)
                ? storeName
                : organizationName + " - Main Branch";
        Long storeId = storeProvisioningContract.provisionFirstStore(
                organizationId, effectiveStoreCode, effectiveStoreName);

        // 4. Admin user (defaults: "<org code lowercase>-admin" with a random password).
        String effectiveUsername = hasText(adminUsername)
                ? adminUsername
                : organizationCode.toLowerCase(Locale.ROOT) + DEFAULT_ADMIN_SUFFIX;
        String generatedPassword = null;
        String effectivePassword = adminPassword;
        if (!hasText(effectivePassword)) {
            effectivePassword = generatePassword();
            generatedPassword = effectivePassword;
        }
        String effectiveFullName = hasText(adminFullName) ? adminFullName : DEFAULT_ADMIN_DISPLAY_NAME;
        Long adminUserId = userProvisioningContract.provisionAdminUser(
                organizationId, effectiveUsername, adminEmail, effectiveFullName,
                effectivePassword, storeId);

        // 5. Make the admin user an Organization Admin (kept in the auth contract — the
        //    user module must not depend on auth, which would close a module cycle).
        roleProvisioningContract.assignRoleToUser(
                organizationId, adminUserId, RoleProvisioningContract.ORGANIZATION_ADMIN_ROLE);

        return new OnboardingResult(
                accounts.size(),
                rolesCreated,
                storeId,
                effectiveStoreCode.toUpperCase(Locale.ROOT),
                adminUserId,
                effectiveUsername,
                generatedPassword
        );
    }

    private String generatePassword() {
        StringBuilder password = new StringBuilder(GENERATED_PASSWORD_LENGTH);
        for (int i = 0; i < GENERATED_PASSWORD_LENGTH; i++) {
            password.append(PASSWORD_ALPHABET.charAt(secureRandom.nextInt(PASSWORD_ALPHABET.length())));
        }
        return password.toString();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
