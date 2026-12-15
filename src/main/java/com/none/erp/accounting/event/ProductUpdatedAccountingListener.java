package com.none.erp.accounting.event;

import com.none.erp.product.event.ProductUpdatedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener for product master-data changes. No balanced journal posting
 * applies to master data; the listener exists so ledger-side reactions that need a product
 * seam (e.g. revaluation on costing change) have a single place to attach, and so event flow
 * is observable in logs.
 */
@Component
public class ProductUpdatedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(ProductUpdatedAccountingListener.class);

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(ProductUpdatedEvent event) {
        log.debug("Product {} updated (organization {}); no ledger posting applies to master data",
                event.productId(), event.organizationId());
    }
}
