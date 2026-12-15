package com.none.erp.reporting.application.projection;

import com.none.erp.reporting.application.dto.ReportingReadModelDto;
import com.none.erp.reporting.application.projection.projector.DailySalesSummaryProjector;
import com.none.erp.reporting.application.projection.projector.PaymentMethodBreakdownProjector;
import com.none.erp.reporting.application.projection.projector.SalesByProductProjector;
import com.none.erp.reporting.application.projection.projector.TaxSummaryProjector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Exercises the projectors through the real {@link ProjectionDispatcher} against an in-memory
 * accumulating repository, proving aggregation correctness and idempotency (the point of the
 * cursor + natural-key upsert design).
 */
class ProjectionDispatcherTest {

    private static final LocalDate DAY = LocalDate.of(2026, 8, 28);

    private InMemoryReportingReadModelRepository repository;
    private ProjectionDispatcher dispatcher;

    @BeforeEach
    void setUp() {
        repository = new InMemoryReportingReadModelRepository();
        dispatcher = new ProjectionDispatcher(List.of(
                new DailySalesSummaryProjector(repository),
                new SalesByProductProjector(repository),
                new TaxSummaryProjector(repository),
                new PaymentMethodBreakdownProjector(repository)
        ));
    }

    private ReportingEventEnvelope saleEnvelope(long outboxId, String subtotal, String discount, String tax,
                                                String grand, long productId, String qty, String net,
                                                String lineTax, String cost, String margin) {
        SaleCompletedReadModel sale = new SaleCompletedReadModel(
                outboxId, "S-" + outboxId, 9L, DAY, "INR",
                new BigDecimal(subtotal), new BigDecimal(discount), new BigDecimal(tax), new BigDecimal(grand),
                List.of(new SaleCompletedReadModel.Line(productId, 3L, new BigDecimal(qty), new BigDecimal(net),
                        new BigDecimal(lineTax), new BigDecimal(cost), new BigDecimal(margin))));
        return new ReportingEventEnvelope(outboxId, 7L, "SALE_COMPLETED", "SALE", outboxId, OffsetDateTime.now(), sale);
    }

    @Test
    void dailySalesAggregatesAcrossMultipleSalesOnSameDay() {
        dispatcher.dispatch(saleEnvelope(1, "100.00", "10.00", "9.00", "99.00", 71, "2", "99.00", "9.00", "60.00", "30.00"));
        dispatcher.dispatch(saleEnvelope(2, "200.00", "20.00", "18.00", "198.00", 71, "4", "198.00", "18.00", "120.00", "60.00"));

        assertThat(repository.daily).hasSize(1);
        ReportingReadModelDto.DailySalesRow row = repository.daily.values().iterator().next();
        assertThat(row.saleCount()).isEqualTo(2);
        assertThat(row.grossAmount()).isEqualByComparingTo("300.00");
        assertThat(row.discountAmount()).isEqualByComparingTo("30.00");
        assertThat(row.taxAmount()).isEqualByComparingTo("27.00");
        assertThat(row.netAmount()).isEqualByComparingTo("297.00");
    }

    @Test
    void salesByProductAndTaxSummaryAccumulateAcrossTwoDistinctEvents() {
        dispatcher.dispatch(saleEnvelope(1, "100.00", "10.00", "9.00", "99.00", 71, "2", "99.00", "9.00", "60.00", "30.00"));
        dispatcher.dispatch(saleEnvelope(2, "50.00", "0.00", "4.50", "54.50", 71, "1", "54.50", "4.50", "30.00", "20.00"));

        ReportingReadModelDto.SalesByProductRow product = repository.byProduct.values().iterator().next();
        assertThat(product.quantity()).isEqualByComparingTo("3.000");
        assertThat(product.netAmount()).isEqualByComparingTo("153.50");
        assertThat(product.costAmount()).isEqualByComparingTo("90.00");
        assertThat(product.marginAmount()).isEqualByComparingTo("50.00");

        ReportingReadModelDto.TaxSummaryRow taxRow = repository.tax.values().iterator().next();
        assertThat(taxRow.taxableAmount()).isEqualByComparingTo("150.00");
        assertThat(taxRow.taxAmount()).isEqualByComparingTo("13.50");
        assertThat(taxRow.documentCount()).isEqualTo(2);
    }

    @Test
    void paymentAndInventoryProjectorsAreInertWhenNoTypedPayloadIsPresent() {
        // SALE_COMPLETED does not match the payment/inventory skeletons, and even if dispatched with a
        // null payload their apply() must no-op (they activate only once EPIC-D emits real payloads).
        dispatcher.dispatch(saleEnvelope(1, "100.00", "10.00", "9.00", "99.00", 71, "2", "99.00", "9.00", "60.00", "30.00"));
        assertThat(repository.payment).isEmpty();
        assertThat(repository.inventory).isEmpty();

        dispatcher.dispatch(new ReportingEventEnvelope(2L, 7L, "PaymentCaptured", "PAYMENT", 2L,
                OffsetDateTime.now(), null));
        assertThat(repository.payment).isEmpty();
    }

    @Test
    void paymentMethodBreakdownMathCapturesAndRefunds() {
        PaymentMethodBreakdownProjector projector = new PaymentMethodBreakdownProjector(repository);

        PaymentEventReadModel captured = new PaymentEventReadModel(1L, 9L, DAY, "CARD", new BigDecimal("100.00"));
        projector.apply(new ReportingEventEnvelope(1L, 7L, PaymentMethodBreakdownProjector.PAYMENT_CAPTURED,
                "PAYMENT", 1L, OffsetDateTime.now(), captured));
        PaymentEventReadModel captured2 = new PaymentEventReadModel(2L, 9L, DAY, "CARD", new BigDecimal("40.00"));
        projector.apply(new ReportingEventEnvelope(2L, 7L, PaymentMethodBreakdownProjector.PAYMENT_CAPTURED,
                "PAYMENT", 2L, OffsetDateTime.now(), captured2));
        PaymentEventReadModel refunded = new PaymentEventReadModel(3L, 9L, DAY, "CARD", new BigDecimal("30.00"));
        projector.apply(new ReportingEventEnvelope(3L, 7L, PaymentMethodBreakdownProjector.PAYMENT_REFUNDED,
                "PAYMENT", 3L, OffsetDateTime.now(), refunded));

        ReportingReadModelDto.PaymentMethodRow row = repository.payment.values().iterator().next();
        assertThat(row.paymentMethod()).isEqualTo("CARD");
        assertThat(row.transactionCount()).isEqualTo(2); // two captures; refund does not add a transaction
        assertThat(row.amount()).isEqualByComparingTo("110.00"); // 100 + 40 - 30
    }
}
