package com.none.erp.accounting.event;

import com.none.erp.accounting.application.service.EventLedgerPostingService;
import com.none.erp.accounting.domain.repository.LedgerFailureRepository;
import com.none.erp.payment.event.PaymentRefundedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener that records a refund paid out to a customer (debit receivable,
 * credit cash). Paired with {@link SaleReturnedAccountingListener}, the two entries net the
 * receivable back out while reducing revenue and cash.
 *
 * <p>Reacts to {@link PaymentRefundedEvent} {@link TransactionPhase#AFTER_COMMIT AFTER_COMMIT};
 * the write runs in its own transaction inside {@link EventLedgerPostingService}
 * ({@code REQUIRES_NEW}).</p>
 */
@Component
public class PaymentRefundedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentRefundedAccountingListener.class);

    private final EventLedgerPostingService postingService;
    private final LedgerFailureRepository failureRepository;

    public PaymentRefundedAccountingListener(EventLedgerPostingService postingService,
                                             LedgerFailureRepository failureRepository) {
        this.postingService = postingService;
        this.failureRepository = failureRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PaymentRefundedEvent event) {
        try {
            postingService.onPaymentRefunded(event);
        } catch (RuntimeException exception) {
            log.error("Failed to post payment refund {} (organization {})",
                    event.refundId(), event.organizationId(), exception);
            failureRepository.record(event.organizationId(), "REFUND", event.refundId(),
                    "PAYMENT_REFUNDED", exception.getMessage());
        }
    }
}
