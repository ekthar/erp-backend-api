package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.service.JournalPostingEngine.PostingLine;
import com.none.erp.accounting.application.service.JournalPostingEngine.PostingRequest;
import com.none.erp.adjustment.event.InventoryAdjustedEvent;
import com.none.erp.payment.event.PaymentCapturedEvent;
import com.none.erp.payment.event.PaymentRefundedEvent;
import com.none.erp.sale.event.SaleReturnedEvent;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
    private final DSLContext dsl;

    public EventLedgerPostingService(JournalPostingEngine postingEngine, PostingRuleResolver postingRules,
                                     DSLContext dsl) {
        this.postingEngine = postingEngine;
        this.postingRules = postingRules;
        this.dsl = dsl;
    }

    /**
     * Reverses the revenue-side effect of a returned sale: debit revenue and debit the
     * output-tax liability accounts for the GST embedded in the refund, credit receivable
     * for the full refunded amount. The refund is prorated against the sale's grand total
     * (from the {@code sale_taxes} snapshot) so a partial return reverses only its share
     * of the output CGST/SGST/IGST/cess credited at sale time. The cash payout leg is
     * posted later by {@link #onPaymentRefunded}; together the two entries net the
     * receivable back out. The entry is balanced by construction: the revenue debit is
     * the refund minus the reversed tax, so total debits always equal the receivable
     * credit.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onSaleReturned(SaleReturnedEvent event) {
        BigDecimal refundAmount = money(event.refundAmount());
        if (refundAmount.signum() <= 0) {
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

        Map<String, BigDecimal> taxDebits = outputTaxReversals(event, refundAmount);
        BigDecimal taxTotal = taxDebits.values().stream()
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal revenueDebit = refundAmount.subtract(taxTotal).setScale(2, RoundingMode.HALF_UP);
        if (revenueDebit.signum() < 0) {
            // Pathological rounding on a near-zero refund: fall back to the pre-tax
            // behaviour rather than emitting a negative revenue line.
            taxDebits = Map.of();
            revenueDebit = refundAmount;
        }

        List<PostingLine> lines = new ArrayList<>();
        if (revenueDebit.signum() > 0) {
            lines.add(new PostingLine(revenueAccountId, revenueDebit, null, null, null, event.returnNo(), null));
        }
        for (var taxDebit : taxDebits.entrySet()) {
            Long taxAccountId = postingRules
                    .resolveOptional(event.organizationId(), SOURCE_SALE_RETURNED, taxDebit.getKey())
                    .or(() -> postingRules.resolveOptional(event.organizationId(), "SALE", taxDebit.getKey()))
                    .orElse(null);
            if (taxAccountId == null) {
                // No output-tax account configured: keep the entry balanced by folding the
                // tax share into the revenue debit instead of dropping the receivable credit.
                revenueDebit = revenueDebit.add(taxDebit.getValue()).setScale(2, RoundingMode.HALF_UP);
                continue;
            }
            lines.add(new PostingLine(taxAccountId, taxDebit.getValue(), null, null, null, event.returnNo(), null));
        }
        if (revenueDebit.signum() > 0) {
            // Adjust the revenue line already added (or add it back when revenue was zero).
            lines.removeIf(line -> line.accountId().equals(revenueAccountId));
            lines.add(0, new PostingLine(revenueAccountId, revenueDebit, null, null, null, event.returnNo(), null));
        }
        lines.add(new PostingLine(receivableAccountId, null, refundAmount, null, null, event.returnNo(), null));
        postingEngine.post(new PostingRequest(event.organizationId(), null, entryDate(event.returnedAt()),
                SOURCE_SALE_RETURNED, event.returnId(), "Sale return " + event.returnNo(), lines));
    }

    /**
     * Computes the per-component output-tax debit for a refund by prorating the tax
     * snapshot captured at sale time. Keys are posting-rule keys (OUTPUT_CGST, ...),
     * values are the debit amounts; components with no snapshot or a zero share are
     * omitted.
     */
    private Map<String, BigDecimal> outputTaxReversals(SaleReturnedEvent event, BigDecimal refundAmount) {
        var componentField = field("tax_component", String.class);
        var taxableField = field("coalesce(sum(taxable_amount), 0)", BigDecimal.class);
        var taxField = field("coalesce(sum(tax_amount), 0)", BigDecimal.class);
        var snapshot = dsl.select(componentField, taxableField, taxField)
                .from(table("sale_taxes"))
                .where(field("sale_id", Long.class).eq(event.saleId()))
                .groupBy(componentField)
                .fetch();

        BigDecimal taxableTotal = snapshot.stream()
                .map(r -> r.get(taxableField))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal grandTotal = taxableTotal.add(snapshot.stream()
                        .map(r -> r.get(taxField))
                        .reduce(BigDecimal.ZERO, BigDecimal::add))
                .setScale(2, RoundingMode.HALF_UP);
        BigDecimal ratio = grandTotal.signum() > 0
                ? refundAmount.divide(grandTotal, 8, RoundingMode.HALF_UP).min(BigDecimal.ONE)
                : BigDecimal.ZERO;

        Map<String, BigDecimal> debits = new LinkedHashMap<>();
        if (ratio.signum() <= 0) {
            return debits;
        }
        for (Record row : snapshot) {
            BigDecimal componentAmount = money(row.get(taxField).multiply(ratio));
            if (componentAmount.signum() <= 0) {
                continue;
            }
            String component = row.get(componentField) == null ? "" : row.get(componentField).trim().toUpperCase();
            String ruleKey = switch (component) {
                case "CGST" -> "OUTPUT_CGST";
                case "SGST" -> "OUTPUT_SGST";
                case "IGST" -> "OUTPUT_IGST";
                case "CESS" -> "OUTPUT_CESS";
                default -> null;
            };
            if (ruleKey != null) {
                debits.merge(ruleKey, componentAmount, BigDecimal::add);
            }
        }
        return debits;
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
