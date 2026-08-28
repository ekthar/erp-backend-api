package com.none.erp.reporting.application.projection;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Reporting-LOCAL, minimal projection of the {@code SALE_COMPLETED} outbox payload.
 *
 * <p>This mirrors only the fields the reporting read models actually need. It is a
 * reporting-owned input record (NOT the operational sale/event class), so it will not
 * collide with EPIC-A/D event classes on merge. The mapper in
 * {@link com.none.erp.reporting.application.projection.ReportingOutboxEventMapper}
 * parses the outbox JSON into this shape.</p>
 */
public record SaleCompletedReadModel(
        Long saleId,
        String saleNo,
        Long storeId,
        LocalDate businessDate,
        String currency,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal grandTotal,
        List<Line> lines
) {

    /** Minimal reporting-local view of a sale line. */
    public record Line(
            Long productId,
            Long productUnitId,
            BigDecimal quantity,
            BigDecimal netAmount,
            BigDecimal taxAmount,
            BigDecimal costAmount,
            BigDecimal marginAmount
    ) {
    }
}
