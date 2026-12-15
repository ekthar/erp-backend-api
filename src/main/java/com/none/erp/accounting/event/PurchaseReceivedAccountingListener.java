package com.none.erp.accounting.event;

import com.none.erp.purchasing.event.PurchaseReceivedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener for purchase receipts. The full financial effect of a purchase —
 * inventory, input taxes, and accounts payable — is posted synchronously at invoice time through
 * purchasing's {@code AccountingPostingContract}, implemented by accounting's
 * {@code PurchaseLedgerPostingService}. A receipt-time posting would double-count inventory and
 * payable (no GR/IR clearing account is modeled), so this listener only records receipt flow for
 * traceability.
 */
@Component
public class PurchaseReceivedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(PurchaseReceivedAccountingListener.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PurchaseReceivedEvent event) {
        log.debug("Purchase receipt {} received (organization {}); financial posting happens at invoice time",
                event.receiptId(), event.organizationId());
    }
}
