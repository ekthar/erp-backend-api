package com.none.erp.accounting.application.service;

import com.none.erp.accounting.domain.enums.JournalEntryStatus;
import com.none.erp.accounting.domain.repository.SalePostingRepository;
import com.none.erp.sale.event.SaleCompletedEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;

/**
 * Owns the accounting-side ledger posting for completed sales.
 *
 * <p>This logic previously lived in {@code com.none.erp.sale.application.service.SaleAccountingPostingService},
 * which was a module-boundary violation (the sale module wrote accounting-owned tables). It now lives in and
 * is owned by the accounting module; all persistence goes through {@link SalePostingRepository}.</p>
 *
 * <p>The posting runs in its own transaction ({@link Propagation#REQUIRES_NEW}) because it is invoked from a
 * {@code @TransactionalEventListener(AFTER_COMMIT)} handler, which fires after the publishing transaction has
 * already committed.</p>
 */
@Service
public class SaleLedgerPostingService {

    private final SalePostingRepository salePostingRepository;

    public SaleLedgerPostingService(SalePostingRepository salePostingRepository) {
        this.salePostingRepository = salePostingRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void post(SaleCompletedEvent sale) {
        var mapping = salePostingRepository.findLedgerMapping(sale.organizationId()).orElse(null);
        if (mapping == null) {
            return;
        }
        if (salePostingRepository.existsPostedEntryForSale(sale.organizationId(), sale.saleId())) {
            return;
        }

        Long revenue = activeAccount(mapping.revenueAccountId(), sale.organizationId(), "Revenue");
        Long tax = mapping.outputCgstAccountId();
        BigDecimal taxAmount = money(sale.taxAmount());
        if (taxAmount.signum() > 0) {
            tax = activeAccount(tax, sale.organizationId(), "Output tax");
        }
        Long receivable = mapping.receivableAccountId();
        if (receivable == null) {
            throw new IllegalStateException("Receivable account mapping is required for sale posting");
        }
        receivable = activeAccount(receivable, sale.organizationId(), "Receivable");

        long entryId = salePostingRepository.insertJournalEntry(new SalePostingRepository.SaleJournalHeader(
                sale.organizationId(), sale.storeId(), "SALE-" + sale.saleId(), sale.businessDate(),
                "SALE", sale.saleId(), "Sale " + sale.saleNo(), JournalEntryStatus.POSTED.code(), OffsetDateTime.now()));

        BigDecimal revenueAmount = money(sale.grandTotal()).subtract(taxAmount).setScale(2, RoundingMode.HALF_UP);
        line(entryId, revenue, BigDecimal.ZERO, revenueAmount, sale.saleId());
        if (taxAmount.signum() > 0) {
            line(entryId, tax, BigDecimal.ZERO, taxAmount, sale.saleId());
        }
        long receivableLine = line(entryId, receivable, money(sale.grandTotal()), BigDecimal.ZERO, sale.saleId());

        if (sale.customerId() != null) {
            salePostingRepository.insertReceivable(new SalePostingRepository.SubLedgerMovement(
                    sale.organizationId(), sale.customerId(), receivableLine, "SALE_INVOICE", sale.saleId(),
                    money(sale.grandTotal()), BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP),
                    money(sale.grandTotal()), sale.businessDate()));
        }
    }

    private Long activeAccount(Long accountId, Long organizationId, String label) {
        if (accountId == null || !salePostingRepository.accountIsActive(accountId, organizationId)) {
            throw new IllegalStateException(label + " account mapping is invalid");
        }
        return accountId;
    }

    private long line(long entryId, long accountId, BigDecimal debit, BigDecimal credit, Long saleId) {
        return salePostingRepository.insertJournalLine(entryId, accountId, money(debit), money(credit), "SALE:" + saleId);
    }

    private BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }
}
