package com.none.erp.accounting.application.service;

import com.none.erp.accounting.contract.ChartOfAccountsProvisioningContract;
import com.none.erp.accounting.infrastructure.persistence.jooq.JooqChartOfAccountsProvisioningRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Default implementation of the cross-module chart-of-accounts provisioning contract.
 * Seeds the standard group tree and one account per key leaf for a newly created
 * organization, using the V525 baseline conventions (numeric group/account codes unique
 * per organization, group types ASSET/LIABILITY/EQUITY/INCOME/EXPENSE, is_system groups).
 *
 * <p>Idempotent: when the organization already has account groups (for example a custom
 * chart of accounts), creation is skipped entirely and the well-known accounts are
 * resolved by their account codes instead.
 */
@Service
public class ChartOfAccountsProvisioningContractImpl implements ChartOfAccountsProvisioningContract {

    public static final String KEY_CASH = "CASH";
    public static final String KEY_BANK = "BANK";
    public static final String KEY_AR = "AR";
    public static final String KEY_AP = "AP";
    public static final String KEY_GST_PAYABLE = "GST_PAYABLE";
    public static final String KEY_SALES = "SALES";
    public static final String KEY_PURCHASE = "PURCHASE";
    public static final String KEY_CAPITAL = "CAPITAL";
    public static final String KEY_CASH_EXCESS_SHORTAGE = "CASH_EXCESS_SHORTAGE";

    /** One standard account group. Parents are declared by code and resolved at insert time. */
    private record GroupSpec(String code, String name, String groupType, String parentCode) {
    }

    /** One standard ledger account placed inside a leaf group; {@code key} is the well-known key. */
    private record AccountSpec(String key, String code, String name, String accountType,
                               String groupCode, boolean controlAccount) {
    }

    private static final List<GroupSpec> GROUPS = List.of(
            // Assets
            new GroupSpec("1000", "Assets", "ASSET", null),
            new GroupSpec("1100", "Current Assets", "ASSET", "1000"),
            new GroupSpec("1110", "Cash", "ASSET", "1100"),
            new GroupSpec("1120", "Bank", "ASSET", "1100"),
            new GroupSpec("1130", "Accounts Receivable", "ASSET", "1100"),
            new GroupSpec("1140", "Inventory", "ASSET", "1100"),
            new GroupSpec("1200", "Fixed Assets", "ASSET", "1000"),
            // Liabilities
            new GroupSpec("2000", "Liabilities", "LIABILITY", null),
            new GroupSpec("2100", "Current Liabilities", "LIABILITY", "2000"),
            new GroupSpec("2110", "Accounts Payable", "LIABILITY", "2100"),
            new GroupSpec("2120", "GST Payable", "LIABILITY", "2100"),
            new GroupSpec("2200", "Loans", "LIABILITY", "2000"),
            // Equity
            new GroupSpec("3000", "Equity", "EQUITY", null),
            new GroupSpec("3100", "Capital", "EQUITY", "3000"),
            new GroupSpec("3200", "Retained Earnings", "EQUITY", "3000"),
            // Income
            new GroupSpec("4000", "Income", "INCOME", null),
            new GroupSpec("4100", "Sales Income", "INCOME", "4000"),
            new GroupSpec("4200", "Other Income", "INCOME", "4000"),
            // Expenses
            new GroupSpec("5000", "Expenses", "EXPENSE", null),
            new GroupSpec("5100", "Purchases", "EXPENSE", "5000"),
            new GroupSpec("5110", "Salaries", "EXPENSE", "5000"),
            new GroupSpec("5120", "Rent", "EXPENSE", "5000"),
            new GroupSpec("5130", "Utilities", "EXPENSE", "5000"),
            new GroupSpec("5140", "Cash Excess/Shortage", "EXPENSE", "5000"),
            new GroupSpec("5150", "Discount Allowed", "EXPENSE", "5000"),
            new GroupSpec("5160", "Freight", "EXPENSE", "5000")
    );

    private static final List<AccountSpec> ACCOUNTS = List.of(
            new AccountSpec(KEY_CASH, "1010", "Cash in Hand", "ASSET", "1110", false),
            new AccountSpec(KEY_BANK, "1020", "Bank Account", "ASSET", "1120", false),
            new AccountSpec(KEY_AR, "1030", "Accounts Receivable", "ASSET", "1130", true),
            new AccountSpec(KEY_AP, "2010", "Accounts Payable", "LIABILITY", "2110", true),
            new AccountSpec(KEY_GST_PAYABLE, "2100", "GST Payable", "LIABILITY", "2120", false),
            new AccountSpec(KEY_CAPITAL, "3010", "Capital Account", "EQUITY", "3100", false),
            new AccountSpec(KEY_SALES, "4010", "Sales Revenue", "INCOME", "4100", false),
            new AccountSpec(KEY_PURCHASE, "5010", "Purchases", "EXPENSE", "5100", false),
            new AccountSpec(KEY_CASH_EXCESS_SHORTAGE, "5140", "Cash Excess/Shortage", "EXPENSE", "5140", false)
    );

    private final JooqChartOfAccountsProvisioningRepository repository;

    public ChartOfAccountsProvisioningContractImpl(JooqChartOfAccountsProvisioningRepository repository) {
        this.repository = repository;
    }

    @Override
    @Transactional
    public Map<String, Long> provisionBaseline(Long organizationId, String baseCurrency) {
        if (repository.hasAnyGroup(organizationId)) {
            // The organization already has a chart of accounts — resolve the well-known
            // accounts by code and change nothing.
            return resolveExisting(organizationId);
        }

        String currency = baseCurrency != null && !baseCurrency.isBlank() ? baseCurrency : "INR";
        Long actorId = CurrentUserContext.getCurrentUserId().orElse(null);

        for (GroupSpec group : GROUPS) {
            Long parentId = group.parentCode() == null
                    ? null
                    : repository.findGroupIdByCode(organizationId, group.parentCode())
                            .orElseThrow(() -> new IllegalStateException(
                                    "Parent group " + group.parentCode() + " was not provisioned for organization "
                                            + organizationId));
            repository.insertGroup(organizationId, parentId, group.code(), group.name(),
                    group.groupType(), actorId);
        }

        Map<String, Long> accountIds = new LinkedHashMap<>();
        for (AccountSpec account : ACCOUNTS) {
            Long groupId = repository.findGroupIdByCode(organizationId, account.groupCode())
                    .orElseThrow(() -> new IllegalStateException(
                            "Group " + account.groupCode() + " was not provisioned for organization "
                                    + organizationId));
            long accountId = repository.insertAccount(organizationId, groupId, account.code(),
                    account.name(), account.accountType(), currency, account.controlAccount(), actorId);
            accountIds.put(account.key(), accountId);
        }
        return accountIds;
    }

    private Map<String, Long> resolveExisting(Long organizationId) {
        List<String> codes = ACCOUNTS.stream().map(AccountSpec::code).toList();
        Map<String, Long> byCode = repository.findAccountIdsByCodes(organizationId, codes);
        Map<String, Long> result = new LinkedHashMap<>();
        for (AccountSpec account : ACCOUNTS) {
            Long accountId = byCode.get(account.code());
            if (accountId != null) {
                result.put(account.key(), accountId);
            }
        }
        return result;
    }
}
