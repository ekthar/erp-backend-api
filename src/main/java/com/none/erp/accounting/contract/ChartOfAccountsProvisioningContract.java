package com.none.erp.accounting.contract;

import java.util.Map;

/**
 * Cross-module port for baseline chart-of-accounts provisioning, owned by the accounting
 * module. The organization onboarding flow depends on this contract instead of reaching
 * into accounting tables, keeping the account_groups/accounts writes inside the owning
 * module (same boundary pattern as {@link AccountingPostingContract}).
 */
public interface ChartOfAccountsProvisioningContract {

    /**
     * Seeds the standard account-group tree and the well-known accounts for a newly created
     * organization. Group codes/types and account codes/types follow the V525 baseline
     * conventions (numeric string codes unique per organization; group types ASSET,
     * LIABILITY, EQUITY, INCOME, EXPENSE).
     *
     * <p>Idempotent: when the organization already has account groups, nothing is created
     * and the existing well-known accounts are resolved by their account codes.
     *
     * @param organizationId the organization to provision (never the caller's tenant — the
     *                       target organization is explicit)
     * @param baseCurrency   ISO currency code for the seeded accounts
     * @return map of well-known account key (CASH, BANK, AR, AP, GST_PAYABLE, SALES,
     *         PURCHASE, CAPITAL, CASH_EXCESS_SHORTAGE) to the account id
     */
    Map<String, Long> provisionBaseline(Long organizationId, String baseCurrency);
}
