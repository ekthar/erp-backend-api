package com.none.erp.sale.infrastructure.persistence.jooq;

import com.none.erp.sale.application.service.SalePaymentPort;
import com.none.erp.payment.application.service.RazorpayGatewayPort;
import com.none.erp.payment.domain.repository.PaymentGatewayOrderRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Component
public class JooqSalePaymentPort implements SalePaymentPort {
    private final DSLContext dsl;
    private final PaymentGatewayOrderRepository gatewayOrderRepository;
    private final ObjectProvider<RazorpayGatewayPort> razorpayGatewayProvider;

    public JooqSalePaymentPort(DSLContext dsl,
                               PaymentGatewayOrderRepository gatewayOrderRepository,
                               ObjectProvider<RazorpayGatewayPort> razorpayGatewayProvider) {
        this.dsl = dsl;
        this.gatewayOrderRepository = gatewayOrderRepository;
        this.razorpayGatewayProvider = razorpayGatewayProvider;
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
                                        BigDecimal saleTotal, String idempotencyKey,
                                        BigDecimal tenderedAmount, BigDecimal changeAmount,
                                        List<PaymentAllocation> allocations) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))",
                organizationId + ":payment-capture:" + idempotencyKey);
        Optional<PaymentCaptureResult> previous = findCapture(organizationId, saleId, idempotencyKey);
        if (previous.isPresent()) {
            return previous.get();
        }

        BigDecimal appliedAmount = allocations.stream().map(PaymentAllocation::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        if (appliedAmount.compareTo(saleTotal.setScale(2, RoundingMode.HALF_UP)) != 0) {
            return new PaymentCaptureResult(false, "Applied payment allocations do not equal sale total");
        }
        if (tenderedAmount.setScale(2, RoundingMode.HALF_UP).compareTo(appliedAmount.add(changeAmount).setScale(2, RoundingMode.HALF_UP)) != 0) {
            return new PaymentCaptureResult(false, "Payment settlement totals do not reconcile");
        }
        for (PaymentAllocation allocation : allocations) {
            String methodType = paymentMethodType(organizationId, allocation.paymentMethodId());
            if (methodType == null) {
                return new PaymentCaptureResult(false, "Payment method is not active for the organization");
            }
            if ("RAZORPAY".equalsIgnoreCase(methodType)
                    && !verifyRazorpayAllocation(organizationId, saleId, allocation)) {
                return new PaymentCaptureResult(false, "Razorpay payment could not be verified");
            }
        }
        for (PaymentAllocation allocation : allocations) {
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
        Record capture = dsl.insertInto(table("sale_payment_captures"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("sale_id", Long.class), saleId)
                .set(field("idempotency_key", String.class), idempotencyKey)
                .set(field("tendered_amount", BigDecimal.class), tenderedAmount)
                .set(field("applied_amount", BigDecimal.class), appliedAmount)
                .set(field("change_amount", BigDecimal.class), changeAmount)
                .set(field("created_at", OffsetDateTime.class), OffsetDateTime.now())
                .returning(field("id", Long.class))
                .fetchOne();
        if (capture == null) {
            return new PaymentCaptureResult(false, "Payment capture record was not created");
        }
        return new PaymentCaptureResult(true, "Payment captured", tenderedAmount, appliedAmount, changeAmount);
    }

    private boolean verifyRazorpayAllocation(Long organizationId, Long saleId, PaymentAllocation allocation) {
        if (allocation.referenceNo() == null || allocation.referenceNo().isBlank()
                || allocation.authorizationCode() == null || allocation.authorizationCode().isBlank()) {
            return false;
        }
        var order = gatewayOrderRepository.findLatestBySaleId(organizationId, "RAZORPAY", saleId)
                .filter(value -> allocation.referenceNo().equals(value.providerPaymentId())
                        || value.providerPaymentId() == null)
                .orElse(null);
        if (order == null) return false;
        RazorpayGatewayPort gateway = razorpayGatewayProvider.getIfAvailable();
        if (gateway == null || !gateway.verifyPaymentSignature(
                order.providerOrderId(), allocation.referenceNo(), allocation.authorizationCode())) {
            return false;
        }
        return gatewayOrderRepository.markPaymentVerified(organizationId, "RAZORPAY",
                order.providerOrderId(), allocation.referenceNo(), OffsetDateTime.now());
    }

    @Override
    public Optional<PaymentCaptureResult> findCapture(Long organizationId, Long saleId, String idempotencyKey) {
        return dsl.selectFrom(table("sale_payment_captures"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("sale_id", Long.class).eq(saleId))
                .and(field("idempotency_key", String.class).eq(idempotencyKey))
                .fetchOptional(record -> new PaymentCaptureResult(
                        true,
                        "Payment already captured",
                        record.get(field("tendered_amount", BigDecimal.class)),
                        record.get(field("applied_amount", BigDecimal.class)),
                        record.get(field("change_amount", BigDecimal.class))));
    }

    @Override
    @Transactional
    public PaymentRefundResult refund(Long organizationId, Long saleId, String currency,
                                      BigDecimal refundAmount, Long paymentMethodId, String reason,
                                      String refundNo) {
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))",
                organizationId + ":refund:" + refundNo);
        Optional<Record> existing = dsl.selectFrom(table("refunds"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("refund_no", String.class).eq(refundNo))
                .fetchOptional();
        if (existing.isPresent()) {
            Record record = existing.get();
            boolean sameRefund = saleId.equals(record.get(field("sale_id", Long.class)))
                    && refundAmount.compareTo(record.get(field("amount", BigDecimal.class))) == 0
                    && paymentMethodId.equals(record.get(field("payment_method_id", Long.class)));
            return new PaymentRefundResult(sameRefund,
                    sameRefund ? "Refund already completed" : "Refund number was already used for another refund");
        }
        if (paymentMethodType(organizationId, paymentMethodId) == null) {
            return new PaymentRefundResult(false, "Refund payment method is not active for the organization");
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
