package com.none.erp.reporting.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.reporting.application.dto.ReportingReadModelDto;
import com.none.erp.reporting.application.projection.InMemoryReportingReadModelRepository;
import com.none.erp.reporting.application.projection.ProjectionDispatcher;
import com.none.erp.reporting.application.projection.ReportingOutboxEventMapper;
import com.none.erp.reporting.application.projection.projector.DailySalesSummaryProjector;
import com.none.erp.reporting.application.projection.projector.InventoryValuationProjector;
import com.none.erp.reporting.application.projection.projector.PaymentMethodBreakdownProjector;
import com.none.erp.reporting.application.projection.projector.SalesByProductProjector;
import com.none.erp.reporting.application.projection.projector.TaxSummaryProjector;
import com.none.erp.reporting.domain.repository.ReportingOutboxSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Proves the rebuild path is EXACT (not double-counting) across EVERY read model driven by the
 * replayed feed. This is the regression guard for the double-count bug: a rebuild resets the
 * shared ingestion cursor and replays all SALE_COMPLETED events, so each of daily-sales,
 * sales-by-product and tax-summary is re-accumulated. Unless the rebuild clears every one of
 * those tables first, the replay adds a SECOND full pass on top of the pre-rebuild totals.
 *
 * <p>This test would FAIL against a rebuild that clears only daily-sales (sales-by-product and
 * tax-summary would be doubled) and PASSES once the rebuild clears the full projector-derived
 * clear-set. It uses the real mapper/dispatcher/projectors plus the in-memory repository that
 * reproduces the accumulating upsert semantics.</p>
 */
class ReadModelRebuildServiceTest {

    private static final Long ORG = 42L;

    private InMemoryReportingReadModelRepository readModel;
    private ReportingProjectionService projectionService;
    private ReadModelRebuildService rebuildService;

    private static String saleJson(long saleId) {
        return """
                {"eventType":"SALE_COMPLETED","saleId":%d,"saleNo":"S-%d","storeId":5,
                 "businessDate":"2026-08-28","currency":"INR","subtotal":100.00,"discountAmount":10.00,
                 "taxAmount":9.00,"grandTotal":99.00,
                 "lines":[{"productId":71,"productUnitId":3,"quantity":2,"netAmount":99.00,
                           "taxAmount":9.00,"costAmount":60.00,"marginAmount":30.00}]}
                """.formatted(saleId, saleId);
    }

    @BeforeEach
    void setUp() {
        readModel = new InMemoryReportingReadModelRepository();
        ReportingOutboxEventMapper mapper = new ReportingOutboxEventMapper(new ObjectMapper());
        // Register ALL projectors (including the inert EPIC-D skeletons) so the rebuild's
        // projector-derived clear-set is exercised exactly as it is wired in production.
        ProjectionDispatcher dispatcher = new ProjectionDispatcher(List.of(
                new DailySalesSummaryProjector(readModel),
                new SalesByProductProjector(readModel),
                new TaxSummaryProjector(readModel),
                new PaymentMethodBreakdownProjector(readModel),
                new InventoryValuationProjector(readModel)));
        FakeOutboxSource outboxSource = new FakeOutboxSource();
        outboxSource.rows.add(new ReportingOutboxSource.OutboxRow(1L, ORG, "SALE", 1L, "SALE_COMPLETED", saleJson(1), OffsetDateTime.now()));
        outboxSource.rows.add(new ReportingOutboxSource.OutboxRow(2L, ORG, "SALE", 2L, "SALE_COMPLETED", saleJson(2), OffsetDateTime.now()));
        projectionService = new ReportingProjectionService(outboxSource, mapper, dispatcher, readModel);
        rebuildService = new ReadModelRebuildService(dispatcher, readModel, projectionService);
    }

    @Test
    void rebuildReconstructsEveryReadModelExactlyWithoutDoubleCounting() {
        // Initial ingestion builds up all three SALE_COMPLETED-fed read models.
        projectionService.projectForOrganization(ORG);

        ReportingReadModelDto.DailySalesRow dailyBefore = onlyDaily();
        ReportingReadModelDto.SalesByProductRow productBefore = onlyProduct();
        ReportingReadModelDto.TaxSummaryRow taxBefore = onlyTax();

        // Sanity: two sales aggregated into one row each.
        assertThat(dailyBefore.saleCount()).isEqualTo(2);
        assertThat(dailyBefore.grossAmount()).isEqualByComparingTo("200.00");
        assertThat(productBefore.quantity()).isEqualByComparingTo("4.000");
        assertThat(taxBefore.taxAmount()).isEqualByComparingTo("18.00");

        int replayed = rebuildService.rebuild(ORG);

        assertThat(replayed).isEqualTo(2);

        // Post-rebuild measures must EQUAL pre-rebuild measures across EVERY affected read model.
        ReportingReadModelDto.DailySalesRow dailyAfter = onlyDaily();
        assertThat(dailyAfter.saleCount()).isEqualTo(dailyBefore.saleCount());
        assertThat(dailyAfter.grossAmount()).isEqualByComparingTo(dailyBefore.grossAmount());
        assertThat(dailyAfter.discountAmount()).isEqualByComparingTo(dailyBefore.discountAmount());
        assertThat(dailyAfter.taxAmount()).isEqualByComparingTo(dailyBefore.taxAmount());
        assertThat(dailyAfter.netAmount()).isEqualByComparingTo(dailyBefore.netAmount());

        ReportingReadModelDto.SalesByProductRow productAfter = onlyProduct();
        assertThat(productAfter.quantity()).isEqualByComparingTo(productBefore.quantity());
        assertThat(productAfter.netAmount()).isEqualByComparingTo(productBefore.netAmount());
        assertThat(productAfter.taxAmount()).isEqualByComparingTo(productBefore.taxAmount());
        assertThat(productAfter.costAmount()).isEqualByComparingTo(productBefore.costAmount());
        assertThat(productAfter.marginAmount()).isEqualByComparingTo(productBefore.marginAmount());

        ReportingReadModelDto.TaxSummaryRow taxAfter = onlyTax();
        assertThat(taxAfter.taxableAmount()).isEqualByComparingTo(taxBefore.taxableAmount());
        assertThat(taxAfter.taxAmount()).isEqualByComparingTo(taxBefore.taxAmount());
        assertThat(taxAfter.documentCount()).isEqualTo(taxBefore.documentCount());

        // Exactly one row per read model survives the rebuild (no orphan/duplicate rows).
        assertThat(readModel.daily).hasSize(1);
        assertThat(readModel.byProduct).hasSize(1);
        assertThat(readModel.tax).hasSize(1);
    }

    @Test
    void repeatedRebuildsStayExact() {
        projectionService.projectForOrganization(ORG);
        ReportingReadModelDto.SalesByProductRow productBefore = onlyProduct();
        ReportingReadModelDto.TaxSummaryRow taxBefore = onlyTax();

        rebuildService.rebuild(ORG);
        rebuildService.rebuild(ORG);

        assertThat(onlyProduct().quantity()).isEqualByComparingTo(productBefore.quantity());
        assertThat(onlyTax().taxAmount()).isEqualByComparingTo(taxBefore.taxAmount());
    }

    @Test
    void rebuildRequiresATargetOrganization() {
        org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class,
                () -> rebuildService.rebuild(null));
    }

    /**
     * Regression guard for the rebuild batch-cap bug: a single {@code projectForOrganization} call
     * applies at most {@code DEFAULT_BATCH_SIZE} (200) rows, so a tenant with a backlog larger than
     * one batch used to be only partially rebuilt and {@code eventsReplayed} undercounted. The
     * rebuild now loops until a cycle drains zero rows, so it must replay the FULL backlog and the
     * returned count must equal the total number of events. This test wires a limit-respecting
     * outbox source (unlike the small FakeOutboxSource, which ignores the limit) and seeds 450
     * events (> 2 batches). Against the old single-batch rebuild it would fail (replayed == 200 and
     * saleCount == 200); it passes only when the multi-batch drain is in place.
     */
    @Test
    void rebuildDrainsBacklogLargerThanOneBatch() {
        int totalEvents = 450; // 2 full 200-row batches plus a partial third

        BatchLimitedOutboxSource outboxSource = new BatchLimitedOutboxSource();
        for (int i = 1; i <= totalEvents; i++) {
            outboxSource.rows.add(new ReportingOutboxSource.OutboxRow(
                    (long) i, ORG, "SALE", (long) i, "SALE_COMPLETED", saleJson(i), OffsetDateTime.now()));
        }
        ReportingOutboxEventMapper mapper = new ReportingOutboxEventMapper(new ObjectMapper());
        ProjectionDispatcher dispatcher = new ProjectionDispatcher(List.of(
                new DailySalesSummaryProjector(readModel),
                new SalesByProductProjector(readModel),
                new TaxSummaryProjector(readModel),
                new PaymentMethodBreakdownProjector(readModel),
                new InventoryValuationProjector(readModel)));
        ReportingProjectionService service =
                new ReportingProjectionService(outboxSource, mapper, dispatcher, readModel);
        ReadModelRebuildService rebuild = new ReadModelRebuildService(dispatcher, readModel, service);

        int replayed = rebuild.rebuild(ORG);

        // The full backlog is replayed, not just the first batch.
        assertThat(replayed).isEqualTo(totalEvents);
        // All events share one business date, so they roll into a single daily row whose count
        // equals every replayed event (proving nothing was dropped past the first batch).
        ReportingReadModelDto.DailySalesRow daily = onlyDaily();
        assertThat(daily.saleCount()).isEqualTo(totalEvents);
        assertThat(daily.grossAmount()).isEqualByComparingTo("45000.00"); // 450 * 100.00 subtotal
    }

    private ReportingReadModelDto.DailySalesRow onlyDaily() {
        assertThat(readModel.daily).hasSize(1);
        return readModel.daily.values().iterator().next();
    }

    private ReportingReadModelDto.SalesByProductRow onlyProduct() {
        assertThat(readModel.byProduct).hasSize(1);
        return readModel.byProduct.values().iterator().next();
    }

    private ReportingReadModelDto.TaxSummaryRow onlyTax() {
        assertThat(readModel.tax).hasSize(1);
        return readModel.tax.values().iterator().next();
    }

    /** In-memory outbox source returning rows with id strictly greater than the cursor. */
    private static final class FakeOutboxSource implements ReportingOutboxSource {
        final List<OutboxRow> rows = new ArrayList<>();

        @Override
        public List<OutboxRow> fetchAfter(Long organizationId, long afterId, List<String> eventTypes, int limit) {
            List<OutboxRow> out = new ArrayList<>();
            for (OutboxRow r : rows) {
                if (r.id() > afterId && eventTypes.contains(r.eventType())
                        && (organizationId == null || organizationId.equals(r.organizationId()))) {
                    out.add(r);
                }
            }
            return out;
        }

        @Override
        public List<Long> organizationsWithEvents(List<String> eventTypes) {
            return List.of(ORG);
        }
    }

    /**
     * In-memory outbox source that HONORS the {@code limit} argument, returning at most one batch
     * of rows past the cursor. This reproduces the real jOOQ source's paging so the multi-batch
     * drain (loop until a batch returns zero) is actually exercised.
     */
    private static final class BatchLimitedOutboxSource implements ReportingOutboxSource {
        final List<OutboxRow> rows = new ArrayList<>();

        @Override
        public List<OutboxRow> fetchAfter(Long organizationId, long afterId, List<String> eventTypes, int limit) {
            List<OutboxRow> out = new ArrayList<>();
            for (OutboxRow r : rows) {
                if (r.id() > afterId && eventTypes.contains(r.eventType())
                        && (organizationId == null || organizationId.equals(r.organizationId()))) {
                    out.add(r);
                    if (out.size() >= limit) {
                        break;
                    }
                }
            }
            return out;
        }

        @Override
        public List<Long> organizationsWithEvents(List<String> eventTypes) {
            return List.of(ORG);
        }
    }
}
