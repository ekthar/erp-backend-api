package com.none.erp.accounting.application.service;

import com.none.erp.accounting.application.service.JournalPostingEngine.PostingLine;
import com.none.erp.accounting.application.service.JournalPostingEngine.PostingRequest;
import com.none.erp.adjustment.event.InventoryAdjustedEvent;
import com.none.erp.payment.event.PaymentCapturedEvent;
import com.none.erp.payment.event.PaymentRefundedEvent;
import com.none.erp.sale.event.SaleReturnedEvent;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Result;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.jooq.impl.DSL.field;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit coverage for the event-driven ledger postings: rule-gated no-ops and the balanced line
 * shapes posted for each financial event. Persistence is exercised end-to-end by the CI
 * integration suite against a real Postgres.
 */
class EventLedgerPostingServiceTest {

    private static final long ORGANIZATION_ID = 7L;

    private JournalPostingEngine postingEngine;
    private PostingRuleResolver postingRules;
    private DSLContext dsl;
    private EventLedgerPostingService service;

    @BeforeEach
    void setUp() {
        postingEngine = mock(JournalPostingEngine.class);
        postingRules = mock(PostingRuleResolver.class);
        dsl = mock(DSLContext.class);
        service = new EventLedgerPostingService(postingEngine, postingRules, dsl);
    }

    @Test
    void paymentCapturePostsDebitCashCreditReceivable() {
        when(postingRules.resolveOptional(ORGANIZATION_ID, "PAYMENT_CAPTURED", "CASH"))
                .thenReturn(Optional.of(11L));
        when(postingRules.resolveOptional(ORGANIZATION_ID, "PAYMENT_CAPTURED", "RECEIVABLE"))
                .thenReturn(Optional.of(12L));
        PaymentCapturedEvent event = new PaymentCapturedEvent(ORGANIZATION_ID, 55L, 100L, 3L,
                new BigDecimal("50.00"), "INR", "UPI-REF", "CAPTURED",
                OffsetDateTime.now(), OffsetDateTime.now());

        service.onPaymentCaptured(event);

        PostingRequest request = captureSinglePosting();
        assertThat(request.sourceType()).isEqualTo("PAYMENT_CAPTURED");
        assertThat(request.sourceId()).isEqualTo(55L);
        assertThat(request.lines()).hasSize(2);
        PostingLine cashLine = request.lines().get(0);
        assertThat(cashLine.accountId()).isEqualTo(11L);
        assertThat(cashLine.debit()).isEqualByComparingTo("50.00");
        assertThat(cashLine.credit()).isNull();
        PostingLine receivableLine = request.lines().get(1);
        assertThat(receivableLine.accountId()).isEqualTo(12L);
        assertThat(receivableLine.debit()).isNull();
        assertThat(receivableLine.credit()).isEqualByComparingTo("50.00");
    }

    @Test
    void paymentCaptureSkipsWhenCashRuleIsNotConfigured() {
        when(postingRules.resolveOptional(ORGANIZATION_ID, "PAYMENT_CAPTURED", "CASH"))
                .thenReturn(Optional.empty());

        service.onPaymentCaptured(paymentCapturedEvent());

        verifyNoInteractions(postingEngine);
    }

    @Test
    void paymentRefundPostsDebitReceivableCreditCash() {
        when(postingRules.resolveOptional(ORGANIZATION_ID, "PAYMENT_REFUNDED", "CASH"))
                .thenReturn(Optional.of(11L));
        when(postingRules.resolveOptional(ORGANIZATION_ID, "PAYMENT_REFUNDED", "RECEIVABLE"))
                .thenReturn(Optional.of(12L));
        PaymentRefundedEvent event = new PaymentRefundedEvent(ORGANIZATION_ID, 66L, 100L, 55L,
                "REF-1", new BigDecimal("30.00"), "Damaged", "REFUNDED",
                OffsetDateTime.now(), OffsetDateTime.now());

        service.onPaymentRefunded(event);

        PostingRequest request = captureSinglePosting();
        assertThat(request.sourceType()).isEqualTo("PAYMENT_REFUNDED");
        assertThat(request.lines()).hasSize(2);
        assertThat(request.lines().get(0).accountId()).isEqualTo(12L);
        assertThat(request.lines().get(0).debit()).isEqualByComparingTo("30.00");
        assertThat(request.lines().get(1).accountId()).isEqualTo(11L);
        assertThat(request.lines().get(1).credit()).isEqualByComparingTo("30.00");
    }

    @Test
    void saleReturnWithoutRefundAmountNoOps() {
        SaleReturnedEvent event = new SaleReturnedEvent(ORGANIZATION_ID, 77L, 100L, "RET-1", "Broken",
                "COMPLETED", BigDecimal.ZERO, "INR", List.of(), OffsetDateTime.now(), OffsetDateTime.now());

        service.onSaleReturned(event);

        verifyNoInteractions(postingEngine, postingRules);
    }

    /**
     * The refund is prorated against the grand total captured in the sale_taxes snapshot, so a
     * partial return reverses only its share of the output tax: a 118.00 refund of a sale whose
     * snapshot shows 1000.00 taxable + 180.00 IGST is 10% of the grand total, reversing 18.00 of
     * output IGST and debiting the remaining 100.00 to revenue against a 118.00 receivable credit.
     */
    @Test
    void saleReturnProratesOutputTaxReversalFromSaleTaxSnapshot() {
        when(postingRules.resolveOptional(ORGANIZATION_ID, "SALE_RETURNED", "REVENUE"))
                .thenReturn(Optional.of(31L));
        when(postingRules.resolveOptional(ORGANIZATION_ID, "SALE_RETURNED", "RECEIVABLE"))
                .thenReturn(Optional.of(32L));
        when(postingRules.resolveOptional(ORGANIZATION_ID, "SALE_RETURNED", "OUTPUT_IGST"))
                .thenReturn(Optional.of(33L));

        DSLContext snapshotDsl = DSL.using(new MockConnection(context -> {
            if (context.sql().contains("sale_taxes")) {
                return new MockResult[] { saleTaxSnapshotRow("IGST",
                        new BigDecimal("1000.00"), new BigDecimal("180.00")) };
            }
            return new MockResult[] { new MockResult() };
        }));
        EventLedgerPostingService snapshotService =
                new EventLedgerPostingService(postingEngine, postingRules, snapshotDsl);

        SaleReturnedEvent event = new SaleReturnedEvent(ORGANIZATION_ID, 77L, 100L, "RET-1", "Broken",
                "COMPLETED", new BigDecimal("118.00"), "INR", List.of(), OffsetDateTime.now(), OffsetDateTime.now());

        snapshotService.onSaleReturned(event);

        PostingRequest request = captureSinglePosting();
        assertThat(request.sourceType()).isEqualTo("SALE_RETURNED");
        assertThat(request.lines()).hasSize(3);
        assertThat(request.lines().get(0).accountId()).isEqualTo(31L);
        assertThat(request.lines().get(0).debit()).isEqualByComparingTo("100.00");
        assertThat(request.lines().get(1).accountId()).isEqualTo(33L);
        assertThat(request.lines().get(1).debit()).isEqualByComparingTo("18.00");
        assertThat(request.lines().get(2).accountId()).isEqualTo(32L);
        assertThat(request.lines().get(2).credit()).isEqualByComparingTo("118.00");
        assertThat(request.lines().get(2).debit()).isNull();
    }

    @Test
    void inventoryAdjustmentBuildsBalancedLinesForMixedVariances() {
        when(postingRules.resolveOptional(ORGANIZATION_ID, "INVENTORY_ADJUSTED", "INVENTORY"))
                .thenReturn(Optional.of(21L));
        when(postingRules.resolveOptional(ORGANIZATION_ID, "INVENTORY_ADJUSTED", "INVENTORY_ADJUSTMENT"))
                .thenReturn(Optional.of(22L));
        InventoryAdjustedEvent event = new InventoryAdjustedEvent(ORGANIZATION_ID, 88L, 4L, 9L, "ADJ-1",
                "Cycle count", List.of(
                        line(2, "10.00"),
                        line(-1, "5.00")),
                OffsetDateTime.now());

        service.onInventoryAdjusted(event);

        PostingRequest request = captureSinglePosting();
        assertThat(request.sourceType()).isEqualTo("INVENTORY_ADJUSTED");
        assertThat(request.sourceId()).isEqualTo(88L);
        assertThat(request.lines()).hasSize(4);
        assertThat(request.lines().get(0).accountId()).isEqualTo(21L);
        assertThat(request.lines().get(0).debit()).isEqualByComparingTo("20.00");
        assertThat(request.lines().get(1).accountId()).isEqualTo(22L);
        assertThat(request.lines().get(1).credit()).isEqualByComparingTo("20.00");
        assertThat(request.lines().get(2).accountId()).isEqualTo(22L);
        assertThat(request.lines().get(2).debit()).isEqualByComparingTo("5.00");
        assertThat(request.lines().get(3).accountId()).isEqualTo(21L);
        assertThat(request.lines().get(3).credit()).isEqualByComparingTo("5.00");
        BigDecimal totalDebit = request.lines().stream()
                .map(PostingLine::debit)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalCredit = request.lines().stream()
                .map(PostingLine::credit)
                .filter(amount -> amount != null)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        assertThat(totalDebit).isEqualByComparingTo(totalCredit);
    }

    @Test
    void inventoryAdjustmentSkipsZeroValuedLines() {
        when(postingRules.resolveOptional(ORGANIZATION_ID, "INVENTORY_ADJUSTED", "INVENTORY"))
                .thenReturn(Optional.of(21L));
        when(postingRules.resolveOptional(ORGANIZATION_ID, "INVENTORY_ADJUSTED", "INVENTORY_ADJUSTMENT"))
                .thenReturn(Optional.of(22L));
        InventoryAdjustedEvent event = new InventoryAdjustedEvent(ORGANIZATION_ID, 88L, 4L, 9L, "ADJ-1",
                "Cycle count", List.of(line(3, "0.00")), OffsetDateTime.now());

        service.onInventoryAdjusted(event);

        verifyNoInteractions(postingEngine);
    }

    private static InventoryAdjustedEvent.Line line(int variance, String unitCost) {
        return new InventoryAdjustedEvent.Line(301L, null, null,
                BigDecimal.ONE, BigDecimal.valueOf(1 + variance), BigDecimal.valueOf(variance),
                new BigDecimal(unitCost));
    }

    private static PaymentCapturedEvent paymentCapturedEvent() {
        return new PaymentCapturedEvent(ORGANIZATION_ID, 55L, 100L, 3L,
                new BigDecimal("50.00"), "INR", "UPI-REF", "CAPTURED",
                OffsetDateTime.now(), OffsetDateTime.now());
    }

    private PostingRequest captureSinglePosting() {
        ArgumentCaptor<PostingRequest> captor = ArgumentCaptor.forClass(PostingRequest.class);
        verify(postingEngine).post(captor.capture());
        return captor.getValue();
    }

    /**
     * A single sale_taxes snapshot row matching the shape the service queries:
     * one grouped row per tax component with its taxable and tax totals.
     */
    private static MockResult saleTaxSnapshotRow(String component, BigDecimal taxable, BigDecimal tax) {
        Field<String> componentField = field("tax_component", String.class);
        Field<BigDecimal> taxableField = field("coalesce(sum(taxable_amount), 0)", BigDecimal.class);
        Field<BigDecimal> taxField = field("coalesce(sum(tax_amount), 0)", BigDecimal.class);
        Field<?>[] fields = { componentField, taxableField, taxField };
        DSLContext helper = DSL.using(new MockConnection(ctx -> new MockResult[] { new MockResult() }));
        Result<Record> rows = helper.newResult(fields);
        Record row = helper.newRecord(fields);
        row.setValue(componentField, component);
        row.setValue(taxableField, taxable);
        row.setValue(taxField, tax);
        rows.add(row);
        return new MockResult(rows.size(), rows);
    }
}
