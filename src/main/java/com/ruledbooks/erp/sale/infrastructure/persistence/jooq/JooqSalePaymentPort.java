package com.ruledbooks.erp.sale.infrastructure.persistence.jooq;

import com.ruledbooks.erp.sale.application.service.SalePaymentPort;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Component
public class JooqSalePaymentPort implements SalePaymentPort {
    private final DSLContext dsl;

    public JooqSalePaymentPort(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public String paymentMethodType(Long organizationId, Long paymentMethodId) {
        return dsl.select(field("method_type", String.class))
                .from(table("payment_methods"))
                .where(field("id", Long.class).eq(paymentMethodId))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("is_active", Boolean.class).eq(true))
                .fetchOptional(field("method_type", String.class))
                .map(value -> value.toUpperCase(Locale.ROOT))
                .orElse(null);
    }

    @Override
    @Transactional
    public PaymentCaptureResult capture(Long organizationId, Long saleId, String currency,
                                        BigDecimal saleTotal, List<PaymentAllocation> allocations) {
        BigDecimal allocated = allocations.stream().map(PaymentAllocation::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2);
        if (allocated.compareTo(saleTotal.setScale(2)) != 0) {
            return new PaymentCaptureResult(false, "Applied payment allocations do not equal sale total");
        }
        for (PaymentAllocation allocation : allocations) {
            if (paymentMethodType(organizationId, allocation.paymentMethodId()) == null) {
                return new PaymentCaptureResult(false, "Payment method is not active for the organization");
            }
            Record inserted = dsl.insertInto(table("payments"))
                    .set(field("organization_id", Long.class), organizationId)
                    .set(field("sale_id", Long.class), saleId)
                    .set(field("payment_method_id", Long.class), allocation.paymentMethodId())
                    .set(field("amount", BigDecimal.class), allocation.amount())
                    .set(field("currency", String.class), currency)
                    .set(field("reference_no", String.class), allocation.referenceNo())
                    .set(field("authorization_code", String.class), allocation.authorizationCode())
                    .set(field("status", String.class), allocation.status())
                    .set(field("paid_at", OffsetDateTime.class), allocation.paidAt() == null ? OffsetDateTime.now() : allocation.paidAt())
                    .set(field("received_by", Long.class), allocation.receivedBy())
                    .set(field("created_at", OffsetDateTime.class), OffsetDateTime.now())
                    .returning(field("id", Long.class))
                    .fetchOne();
            if (inserted == null) {
                return new PaymentCaptureResult(false, "Payment record was not created");
            }
        }
        return new PaymentCaptureResult(true, "Payment captured", saleTotal.setScale(2), BigDecimal.ZERO.setScale(2));
    }

    @Override
    @Transactional
    public PaymentRefundResult refund(Long organizationId, Long saleId, String currency,
                                      BigDecimal refundAmount, Long paymentMethodId, String reason,
                                      String idempotencyKey) {
        if (paymentMethodType(organizationId, paymentMethodId) == null) {
            return new PaymentRefundResult(false, "Refund payment method is not active for the organization");
        }
        String suffix = idempotencyKey.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        String refundNo = ("REF-" + suffix);
        if (refundNo.length() > 50) {
            refundNo = refundNo.substring(0, 50);
        }
        Record inserted = dsl.insertInto(table("refunds"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("sale_id", Long.class), saleId)
                .set(field("payment_method_id", Long.class), paymentMethodId)
                .set(field("refund_no", String.class), refundNo)
                .set(field("amount", BigDecimal.class), refundAmount)
                .set(field("reason", String.class), reason)
                .set(field("status", String.class), "COMPLETED")
                .set(field("refunded_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("created_at", OffsetDateTime.class), OffsetDateTime.now())
                .returning(field("id", Long.class))
                .fetchOne();
        return new PaymentRefundResult(inserted != null,
                inserted == null ? "Refund record was not created" : "Refund completed");
    }
}
