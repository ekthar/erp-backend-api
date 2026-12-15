package com.none.erp.accounting.event;

import com.none.erp.customer.event.CustomerUpdatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener for customer master-data changes. No balanced journal posting
 * applies to master data; the listener exists so ledger-side reactions that need a customer
 * seam (e.g. credit-limit driven holds) have a single place to attach, and so event flow is
 * observable in logs.
 */
@Component
public class CustomerUpdatedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(CustomerUpdatedAccountingListener.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(CustomerUpdatedEvent event) {
        log.debug("Customer {} updated (organization {}); no ledger posting applies to master data",
                event.customerId(), event.organizationId());
    }
}
