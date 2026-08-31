package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.service.JournalPostingEngine.PostingLine;
import com.none.erp.accounting.application.service.JournalPostingEngine.PostingRequest;
import com.none.erp.adjustment.event.InventoryAdjustedEvent;
import com.none.erp.payment.event.PaymentCapturedEvent;
import com.none.erp.payment.event.PaymentRefundedEvent;
import com.none.erp.sale.event.SaleReturnedEvent;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Event-driven ledger postings behind the accounting module's AFTER_COMMIT event listeners.
 *
 * <p>Runs in its own transaction ({@code REQUIRES_NEW}) because the publishing transaction has
 * already committed by the time an AFTER_COMMIT listener executes. Every handler resolves its
 * accounts from organization-owned {@code posting_rules} via {@link PostingRuleResolver} and
 * delegates the balanced-entry write to {@link JournalPostingEngine}, which is idempotent on
 * {@code (organizationId, sourceType, sourceId)} so redelivered events never double-post.
 * Organizations that have not configured the rules for a flow simply no-op, mirroring the
 * sale-ledger mapping-miss behaviour.</p>
 */
@Service
public class EventLedgerPostingService {

    private static final String SOURCE_SALE_RETURNED = "SALE_RETURNED";
    private static final String SOURCE_PAYMENT_CAPTURED = "PAYMENT_CAPTURED";
    private static final String SOURCE_PAYMENT_REFUNDED = "PAYMENT_REFUNDED";
    private static final String SOURCE_INVENTORY_ADJUSTED = "INVENTORY_ADJUSTED";

    private final JournalPostingEngine postingEngine;
    private final PostingRuleResolver postingRules;

    public EventLedgerPostingService(JournalPostingEngine postingEngine, PostingRuleResolver postingRules) {
        this.postingEngine = postingEngine;
        this.postingRules = postingRules;
    }

    /**
     * Reverses the revenue-side effect of a returned sale: debit revenue, credit receivable for
     * the refunded amount. The cash payout leg is posted later by {@link #onPaymentRefunded};
     * together the two entries net the receivable back out.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSaleReturned(SaleReturnedEvent event) {
        BigDecimal amount = money(event.refundAmount());
        if (amount.signum() <= 0) {
            return;
        }
        Long revenueAccountId = postingRules
                .resolveOptional(event.organizationId(), SOURCE_SALE_RETURNED, "REVENUE")
                .orElse(null);
        Long receivableAccountId = postingRules
                .resolveOptional(event.organizationId(), SOURCE_SALE_RETURNED, "RECEIVABLE")
                .orElse(null);
        if (revenueAccountId == null || receivableAccountId == null) {
            return;
        }
        List<PostingLine> lines = List.of(
                new PostingLine(revenueAccountId, amount, null, null, null, event.returnNo(), null),
                new PostingLine(receivableAccountId, null, amount, null, null, event.returnNo(), null));
        postingEngine.post(new PostingRequest(event.organizationId(), null, entryDate(event.returnedAt()),
                SOURCE_SALE_RETURNED, event.returnId(), "Sale return " + event.returnNo(), lines));
    }

    /** Settles a captured customer payment: debit cash, credit receivable. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPaymentCaptured(PaymentCapturedEvent event) {
        BigDecimal amount = money(event.amount());
        if (amount.signum() <= 0) {
            return;
        }
        Long cashAccountId = postingRules
                .resolveOptional(event.organizationId(), SOURCE_PAYMENT_CAPTURED, "CASH")
                .orElse(null);
        Long receivableAccountId = postingRules
                .resolveOptional(event.organizationId(), SOURCE_PAYMENT_CAPTURED, "RECEIVABLE")
                .orElse(null);
        if (cashAccountId == null || receivableAccountId == null) {
            return;
        }
        List<PostingLine> lines = List.of(
                new PostingLine(cashAccountId, amount, null, null, null, event.referenceNo(), null),
                new PostingLine(receivableAccountId, null, amount, null, null, event.referenceNo(), null));
        postingEngine.post(new PostingRequest(event.organizationId(), null, entryDate(event.paidAt()),
                SOURCE_PAYMENT_CAPTURED, event.paymentId(), "Payment capture " + event.paymentId(), lines));
    }

    /** Records a refund paid out to the customer: debit receivable, credit cash. */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPaymentRefunded(PaymentRefundedEvent event) {
        BigDecimal amount = money(event.amount());
        if (amount.signum() <= 0) {
            return;
        }
        Long cashAccountId = postingRules
                .resolveOptional(event.organizationId(), SOURCE_PAYMENT_REFUNDED, "CASH")
                .orElse(null);
        Long receivableAccountId = postingRules
                .resolveOptional(event.organizationId(), SOURCE_PAYMENT_REFUNDED, "RECEIVABLE")
                .orElse(null);
        if (cashAccountId == null || receivableAccountId == null) {
            return;
        }
        List<PostingLine> lines = List.of(
                new PostingLine(receivableAccountId, amount, null, null, null, event.refundNo(), null),
                new PostingLine(cashAccountId, null, amount, null, null, event.refundNo(), null));
        postingEngine.post(new PostingRequest(event.organizationId(), null, entryDate(event.refundedAt()),
                SOURCE_PAYMENT_REFUNDED, event.refundId(), "Payment refund " + event.refundNo(), lines));
    }

    /**
     * Values a completed stock count: each line's variance is valued at unit cost and posted as
     * an inventory gain (debit inventory, credit adjustment) or loss (debit adjustment, credit
     * inventory). Because every line contributes one debit and one credit of equal amount, the
     * combined entry stays balanced for mixed-sign variances.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onInventoryAdjusted(InventoryAdjustedEvent event) {
        Long inventoryAccountId = postingRules
                .resolveOptional(event.organizationId(), SOURCE_INVENTORY_ADJUSTED, "INVENTORY")
                .orElse(null);
        Long adjustmentAccountId = postingRules
                .resolveOptional(event.organizationId(), SOURCE_INVENTORY_ADJUSTED, "INVENTORY_ADJUSTMENT")
                .orElse(null);
        if (inventoryAccountId == null || adjustmentAccountId == null) {
            return;
        }
        List<PostingLine> lines = new ArrayList<>();
        for (InventoryAdjustedEvent.Line line : event.lines()) {
            BigDecimal value = lineValue(line.varianceQuantity(), line.unitCost());
            if (value == null) {
                continue;
            }
            if (value.signum() > 0) {
                lines.add(new PostingLine(inventoryAccountId, value, null, null, null, event.adjustmentNo(), null));
                lines.add(new PostingLine(adjustmentAccountId, null, value, null, null, event.adjustmentNo(), null));
            } else {
                lines.add(new PostingLine(adjustmentAccountId, value.negate(), null, null, null, event.adjustmentNo(), null));
                lines.add(new PostingLine(inventoryAccountId, null, value.negate(), null, null, event.adjustmentNo(), null));
            }
        }
        if (lines.isEmpty()) {
            return;
        }
        postingEngine.post(new PostingRequest(event.organizationId(), event.storeId(), entryDate(event.occurredAt()),
                SOURCE_INVENTORY_ADJUSTED, event.adjustmentId(), "Stock adjustment " + event.adjustmentNo(), lines));
    }

    private BigDecimal lineValue(BigDecimal varianceQuantity, BigDecimal unitCost) {
        if (varianceQuantity == null || unitCost == null) {
            return null;
        }
        BigDecimal value = varianceQuantity.multiply(unitCost).setScale(2, RoundingMode.HALF_UP);
        return value.signum() == 0 ? null : value;
    }

    private static BigDecimal money(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(2, RoundingMode.HALF_UP);
    }

    private static LocalDate entryDate(OffsetDateTime at) {
        return at == null ? LocalDate.now() : at.toLocalDate();
    }
}
