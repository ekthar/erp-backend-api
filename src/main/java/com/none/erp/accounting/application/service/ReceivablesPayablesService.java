package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.domain.model.SubLedgerRow;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-side of the AR/AP sub-ledgers: per-party balances, paged listings, and aging.
 *
 * <p>Boundary note: this service reads ONLY the accounting-owned {@code accounts_receivable}
 * and {@code accounts_payable} tables. Settlement/knock-off of these balances against
 * payments is intentionally NOT implemented here because it would require reading
 * payment-module tables. It composes as a follow-up via {@code LedgerPostingContract}
 * once a payment epic supplies settlement events; see FEAT-E findings.</p>
 */
@Service
public class ReceivablesPayablesService {

    private static final int MAX_PAGE_SIZE = 100;

    private final AccountingRepository repository;

    public ReceivablesPayablesService(AccountingRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountingDto.SubLedgerEntryResponse> listReceivables(int page, int size) {
        validatePage(page, size);
        Long org = effectiveOrganizationId();
        long total = repository.countReceivables(org);
        List<AccountingDto.SubLedgerEntryResponse> content = repository
                .listReceivables(org, size, page * size).stream().map(this::entry).toList();
        return PageResponse.of(content, page, size, total);
    }

    @Transactional(readOnly = true)
    public PageResponse<AccountingDto.SubLedgerEntryResponse> listPayables(int page, int size) {
        validatePage(page, size);
        Long org = effectiveOrganizationId();
        long total = repository.countPayables(org);
        List<AccountingDto.SubLedgerEntryResponse> content = repository
                .listPayables(org, size, page * size).stream().map(this::entry).toList();
        return PageResponse.of(content, page, size, total);
    }

    @Transactional(readOnly = true)
    public AccountingDto.PartyBalanceResponse receivableBalance(Long customerId) {
        List<SubLedgerRow> rows = repository.receivablesForParty(effectiveOrganizationId(), customerId);
        return SubLedgerCalculator.partyBalance(customerId, rows);
    }

    @Transactional(readOnly = true)
    public AccountingDto.PartyBalanceResponse payableBalance(Long supplierId) {
        List<SubLedgerRow> rows = repository.payablesForParty(effectiveOrganizationId(), supplierId);
        return SubLedgerCalculator.partyBalance(supplierId, rows);
    }

    @Transactional(readOnly = true)
    public AccountingDto.AgingReportResponse receivablesAging(LocalDate asOf) {
        LocalDate effectiveAsOf = asOf == null ? LocalDate.now() : asOf;
        return SubLedgerCalculator.aging(effectiveAsOf, repository.receivablesAsOf(effectiveOrganizationId(), effectiveAsOf));
    }

    @Transactional(readOnly = true)
    public AccountingDto.AgingReportResponse payablesAging(LocalDate asOf) {
        LocalDate effectiveAsOf = asOf == null ? LocalDate.now() : asOf;
        return SubLedgerCalculator.aging(effectiveAsOf, repository.payablesAsOf(effectiveOrganizationId(), effectiveAsOf));
    }

    private AccountingDto.SubLedgerEntryResponse entry(SubLedgerRow row) {
        return new AccountingDto.SubLedgerEntryResponse(row.id(), row.partyId(), row.documentType(),
                row.documentId(), row.debit(), row.credit(), row.balance(), row.dueDate());
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private void validatePage(int page, int size) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero");
        }
        if (size <= 0 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and " + MAX_PAGE_SIZE);
        }
    }
}
