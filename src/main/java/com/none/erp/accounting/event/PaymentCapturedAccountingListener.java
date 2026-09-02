package com.none.erp.accounting.event;

import com.none.erp.accounting.application.service.EventLedgerPostingService;
import com.none.erp.accounting.domain.repository.LedgerFailureRepository;
import com.none.erp.payment.event.PaymentCapturedEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Accounting-module listener that settles a captured customer payment against the ledger
 * (debit cash, credit receivable).
 *
 * <p>Reacts to {@link PaymentCapturedEvent} {@link TransactionPhase#AFTER_COMMIT AFTER_COMMIT};
 * the write runs in its own transaction inside {@link EventLedgerPostingService}
 * ({@code REQUIRES_NEW}).</p>
 */
@Component
public class PaymentCapturedAccountingListener {

    private static final Logger log = LoggerFactory.getLogger(PaymentCapturedAccountingListener.class);

    private final EventLedgerPostingService postingService;
    private final LedgerFailureRepository failureRepository;

    public PaymentCapturedAccountingListener(EventLedgerPostingService postingService,
                                             LedgerFailureRepository failureRepository) {
        this.postingService = postingService;
        this.failureRepository = failureRepository;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void on(PaymentCapturedEvent event) {
        try {
            postingService.onPaymentCaptured(event);
        } catch (RuntimeException exception) {
            log.error("Failed to post payment capture {} (organization {})",
                    event.paymentId(), event.organizationId(), exception);
            failureRepository.record(event.organizationId(), "PAYMENT", event.paymentId(),
                    "PAYMENT_CAPTURED", exception.getMessage());
        }
    }
}
