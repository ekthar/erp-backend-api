package com.none.erp.accounting.event;

import com.none.erp.accounting.application.service.SaleLedgerPostingService;
import com.none.erp.accounting.domain.repository.LedgerFailureRepository;
import com.none.erp.sale.event.SaleCompletedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener that posts a completed sale to the ledger.
 *
 * <p>It reacts to {@link SaleCompletedEvent} {@link TransactionPhase#AFTER_COMMIT AFTER_COMMIT},
 * so the ledger entry is only written once the sale has durably committed. Because the publishing
 * transaction is already gone by then, the actual write runs in its own transaction inside
 * {@link SaleLedgerPostingService} ({@code REQUIRES_NEW}).</p>
 */
@Component
public class SaleCompletedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(SaleCompletedAccountingListener.class);

    private final SaleLedgerPostingService postingService;
    private final LedgerFailureRepository failureRepository;

    public SaleCompletedAccountingListener(SaleLedgerPostingService postingService,
                                           LedgerFailureRepository failureRepository) {
        this.postingService = postingService;
        this.failureRepository = failureRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(SaleCompletedEvent event) {
        try {
            postingService.post(event);
        } catch (RuntimeException exception) {
            // The sale is already committed; rethrowing would only surface an error for a
            // successfully completed sale. Durable marker instead, for reconciliation to re-drive.
            log.error("Failed to post accounting ledger for sale {} (organization {})",
                    event.saleId(), event.organizationId(), exception);
            failureRepository.record(event.organizationId(), "SALE", event.saleId(),
                    "SALE_COMPLETED", exception.getMessage());
        }
    }
}
