package com.none.erp.reporting.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.reporting.application.dto.ReportingReadModelDto;
import com.none.erp.reporting.application.projection.InMemoryReportingReadModelRepository;
import com.none.erp.reporting.application.projection.ProjectionDispatcher;
import com.none.erp.reporting.application.projection.ReportingOutboxEventMapper;
import com.none.erp.reporting.application.projection.projector.DailySalesSummaryProjector;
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
 * Proves that ingestion is idempotent: replaying the SAME outbox events through the dispatcher
 * yields exactly ONE net effect because the per-org cursor gates already-applied rows. Uses an
 * in-memory outbox source and the real mapper/dispatcher/projectors.
 */
class ReportingProjectionServiceTest {

    private static final Long ORG = 7L;

    private InMemoryReportingReadModelRepository readModel;
    private ReportingProjectionService service;
    private FakeOutboxSource outboxSource;

    private static String saleJson(long saleId) {
        return """
                {"eventType":"SALE_COMPLETED","saleId":%d,"saleNo":"S-%d","storeId":9,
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
        ProjectionDispatcher dispatcher = new ProjectionDispatcher(List.of(
                new DailySalesSummaryProjector(readModel),
                new SalesByProductProjector(readModel),
                new TaxSummaryProjector(readModel)));
        outboxSource = new FakeOutboxSource();
        outboxSource.rows.add(new ReportingOutboxSource.OutboxRow(1L, ORG, "SALE", 1L, "SALE_COMPLETED", saleJson(1), OffsetDateTime.now()));
        outboxSource.rows.add(new ReportingOutboxSource.OutboxRow(2L, ORG, "SALE", 2L, "SALE_COMPLETED", saleJson(2), OffsetDateTime.now()));
        service = new ReportingProjectionService(outboxSource, mapper, dispatcher, readModel);
    }

    @Test
    void firstRunAppliesAllEventsAndAdvancesCursor() {
        int applied = service.projectForOrganization(ORG);

        assertThat(applied).isEqualTo(2);
        assertThat(readModel.currentCursor(ORG, ReportingProjectionService.INGESTION_CURSOR)).isEqualTo(2L);
        ReportingReadModelDto.DailySalesRow row = readModel.daily.values().iterator().next();
        assertThat(row.saleCount()).isEqualTo(2);
        assertThat(row.grossAmount()).isEqualByComparingTo("200.00");
    }

    @Test
    void secondRunIsANoOpBecauseCursorGatesAlreadyAppliedEvents() {
        service.projectForOrganization(ORG);
        int appliedAgain = service.projectForOrganization(ORG);

        // No new rows past the cursor: nothing re-applied, measures NOT doubled.
        assertThat(appliedAgain).isZero();
        ReportingReadModelDto.DailySalesRow row = readModel.daily.values().iterator().next();
        assertThat(row.saleCount()).isEqualTo(2);
        assertThat(row.grossAmount()).isEqualByComparingTo("200.00");
    }

    /** In-memory outbox source that returns rows with id strictly greater than the cursor. */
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
}
