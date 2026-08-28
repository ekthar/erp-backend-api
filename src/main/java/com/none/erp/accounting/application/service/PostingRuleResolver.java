package com.none.erp.accounting.application.service;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.PostingRule;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

/**
 * Reusable, testable resolver that maps a semantic ledger role
 * {@code (sourceType, ruleKey)} to a concrete organization-owned account id, reading the
 * accounting-owned {@code posting_rules} table.
 *
 * <p>This is the accounting-side seam that EPIC-A's {@code SaleLedgerPostingService} and
 * EPIC-D's event listeners call to pick accounts instead of hardcoding them: they resolve
 * roles such as REVENUE / RECEIVABLE / OUTPUT_CGST / PAYABLE / CASH / INVENTORY here and
 * then hand the resolved lines to {@link JournalPostingEngine}. It fails fast with a typed
 * exception when a required rule is absent, inactive, or points at a foreign/inactive
 * account.</p>
 */
@Service
public class PostingRuleResolver {

    private final AccountingRepository repository;

    public PostingRuleResolver(AccountingRepository repository) {
        this.repository = repository;
    }

    /**
     * Resolves the mapped account id for a required role.
     *
     * @throws AccountingExceptions.PostingRuleMissing when no active rule exists or the
     *         mapped account is inactive/foreign to the organization
     */
    @Transactional(readOnly = true)
    public Long resolveRequired(Long organizationId, String sourceType, String ruleKey) {
        return resolveOptional(organizationId, sourceType, ruleKey)
                .orElseThrow(() -> new AccountingExceptions.PostingRuleMissing(
                        normalize(sourceType), normalize(ruleKey)));
    }

    /**
     * Resolves the mapped account id for an optional role, returning empty when no active
     * rule is configured. An existing rule whose account is inactive/foreign is treated as
     * a hard failure rather than a silent miss.
     */
    @Transactional(readOnly = true)
    public Optional<Long> resolveOptional(Long organizationId, String sourceType, String ruleKey) {
        String source = normalize(sourceType);
        String key = normalize(ruleKey);
        Optional<PostingRule> rule = repository.findPostingRule(organizationId, source, key);
        if (rule.isEmpty() || !rule.get().isActive()) {
            return Optional.empty();
        }
        Long accountId = rule.get().getAccountId();
        if (!repository.accountIsActive(accountId, organizationId)) {
            throw new AccountingExceptions.PostingRuleMissing(source, key);
        }
        return Optional.of(accountId);
    }

    private static String normalize(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Posting rule source/key must not be blank");
        }
        return value.trim().toUpperCase(Locale.ROOT);
    }
}
