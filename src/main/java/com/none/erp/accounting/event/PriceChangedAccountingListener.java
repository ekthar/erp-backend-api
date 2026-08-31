package com.none.erp.accounting.event;

import com.none.erp.pricing.event.PriceChangedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener for price-list changes. A selling-price change has no ledger
 * effect until goods move (revenue is recognized per sale), so no journal posting applies;
 * the listener records price-flow events for traceability and gives revaluation-style
 * reactions a single accounting-side seam to attach to.
 */
@Component
public class PriceChangedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(PriceChangedAccountingListener.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PriceChangedEvent event) {
        log.debug("Price item {} changed (organization {}); no ledger posting applies to price lists",
                event.priceItemId(), event.organizationId());
    }
}
