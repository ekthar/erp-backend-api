package com.none.erp.accounting.event;

import com.none.erp.accounting.application.service.EventLedgerPostingService;
import com.none.erp.accounting.domain.repository.LedgerFailureRepository;
import com.none.erp.sale.event.SaleReturnedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener that reverses the revenue side of a returned sale.
 *
 * <p>Reacts to {@link SaleReturnedEvent} {@link TransactionPhase#AFTER_COMMIT AFTER_COMMIT}, so
 * the reversal is only written once the return has durably committed. The write runs in its own
 * transaction inside {@link EventLedgerPostingService} ({@code REQUIRES_NEW}).</p>
 */
@Component
public class SaleReturnedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(SaleReturnedAccountingListener.class);

    private final EventLedgerPostingService postingService;
    private final LedgerFailureRepository failureRepository;

    public SaleReturnedAccountingListener(EventLedgerPostingService postingService,
                                          LedgerFailureRepository failureRepository) {
        this.postingService = postingService;
        this.failureRepository = failureRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(SaleReturnedEvent event) {
        try {
            postingService.onSaleReturned(event);
        } catch (RuntimeException exception) {
            log.error("Failed to post sale return {} (organization {})",
                    event.returnId(), event.organizationId(), exception);
            failureRepository.record(event.organizationId(), "SALE_RETURN", event.returnId(),
                    "SALE_RETURNED", exception.getMessage());
        }
    }
}
