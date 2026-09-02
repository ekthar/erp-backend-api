package com.none.erp.accounting.event;

import com.none.erp.accounting.application.service.EventLedgerPostingService;
import com.none.erp.accounting.domain.repository.LedgerFailureRepository;
import com.none.erp.adjustment.event.InventoryAdjustedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener that values a completed stock count in the ledger: inventory
 * gains and losses are posted against the organization's inventory-adjustment account.
 *
 * <p>Reacts to {@link InventoryAdjustedEvent} {@link TransactionPhase#AFTER_COMMIT AFTER_COMMIT};
 * the write runs in its own transaction inside {@link EventLedgerPostingService}
 * ({@code REQUIRES_NEW}).</p>
 */
@Component
public class InventoryAdjustedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(InventoryAdjustedAccountingListener.class);

    private final EventLedgerPostingService postingService;
    private final LedgerFailureRepository failureRepository;

    public InventoryAdjustedAccountingListener(EventLedgerPostingService postingService,
                                               LedgerFailureRepository failureRepository) {
        this.postingService = postingService;
        this.failureRepository = failureRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(InventoryAdjustedEvent event) {
        try {
            postingService.onInventoryAdjusted(event);
        } catch (RuntimeException exception) {
            log.error("Failed to post stock adjustment {} (organization {})",
                    event.adjustmentId(), event.organizationId(), exception);
            failureRepository.record(event.organizationId(), "INVENTORY_ADJUSTMENT", event.adjustmentId(),
                    "INVENTORY_ADJUSTED", exception.getMessage());
        }
    }
}
