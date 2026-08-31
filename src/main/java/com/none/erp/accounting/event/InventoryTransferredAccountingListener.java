package com.none.erp.accounting.event;

import com.none.erp.transfer.event.InventoryTransferredEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener for stock transfers. Transfer lines carry quantities only — no
 * valuation — so no balanced journal posting can be derived, and an intra-organization transfer
 * does not change total inventory value. The listener records transfer flow for traceability;
 * per-warehouse inventory accounts would be the seam for a future valuation-aware posting.
 */
@Component
public class InventoryTransferredAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(InventoryTransferredAccountingListener.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(InventoryTransferredEvent event) {
        log.debug("Stock transfer {} received (organization {}); no ledger posting applies to transfers",
                event.transferId(), event.organizationId());
    }
}
