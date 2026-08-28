package com.none.erp.reporting.application.projection.projector;

import com.none.erp.reporting.application.projection.PaymentEventReadModel;
import com.none.erp.reporting.application.projection.ReadModelProjector;
import com.none.erp.reporting.application.projection.ReadModelUpsertSupport;
import com.none.erp.reporting.application.projection.ReportingEventEnvelope;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Projects payment events into {@code reporting_payment_method_breakdown}, keyed by
 * (org, store, business_date, payment_method).
 *
 * <p>EPIC-D ACTIVATION: this projector already handles the EPIC-D {@code PaymentCaptured}
 * (positive amount, +1 transaction) and {@code PaymentRefunded} (negative amount) event types.
 * On THIS base those events are NOT emitted, so the projector is inert: the mapper never
 * produces a {@link PaymentEventReadModel} payload today, and {@link #apply} no-ops when the
 * payload is absent. When EPIC-D lands and starts emitting those events, this projector
 * activates with NO framework or projector change: only the mapper gains the payload parsing.</p>
 */
@Component
public class PaymentMethodBreakdownProjector implements ReadModelProjector {

    public static final String PROJECTION_NAME = "reporting_payment_method_breakdown";
    public static final String PAYMENT_CAPTURED = "PaymentCaptured";
    public static final String PAYMENT_REFUNDED = "PaymentRefunded";

    private final ReportingReadModelRepository repository;

    public PaymentMethodBreakdownProjector(ReportingReadModelRepository repository) {
        this.repository = repository;
    }

    @Override
    public boolean supports(String eventType) {
        return PAYMENT_CAPTURED.equals(eventType) || PAYMENT_REFUNDED.equals(eventType);
    }

    @Override
    public void apply(ReportingEventEnvelope envelope) {
        PaymentEventReadModel payment = envelope.payloadAs(PaymentEventReadModel.class);
        if (payment == null || payment.businessDate() == null || payment.paymentMethod() == null) {
            // Inert on this base: no payment payload is produced until EPIC-D events are emitted.
            return;
        }
        boolean refund = PAYMENT_REFUNDED.equals(envelope.eventType());
        BigDecimal amount = ReadModelUpsertSupport.money(payment.amount());
        if (refund) {
            amount = amount.negate();
        }
        repository.accumulatePaymentMethod(
                envelope.organizationId(),
                payment.storeId(),
                payment.businessDate(),
                payment.paymentMethod(),
                refund ? 0L : 1L,
                amount
        );
    }

    @Override
    public String projectionName() {
        return PROJECTION_NAME;
    }

    @Override
    public void clear(Long organizationId) {
        repository.clearPaymentMethods(organizationId);
    }
}
