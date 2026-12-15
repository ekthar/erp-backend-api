package com.none.erp.sale.event;

import com.none.erp.shared.event.DomainEvent;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Immutable in-process event published when a POS sale is completed.
 *
 * <p>It carries every field a downstream module (e.g. accounting) needs to react to the
 * completion, so listeners never have to read back into the sale module's tables.</p>
 */
public record SaleCompletedEvent(
        Long saleId,
        String saleNo,
        Long organizationId,
        Long storeId,
        Long customerId,
        LocalDate businessDate,
        String currency,
        BigDecimal subtotal,
        BigDecimal discountAmount,
        BigDecimal taxAmount,
        BigDecimal grandTotal,
        List<Line> lines,
        OffsetDateTime occurredAt
) implements DomainEvent {

    public static final String EVENT_TYPE = "SALE_COMPLETED";

    public SaleCompletedEvent {
        lines = lines == null ? List.of() : List.copyOf(lines);
    }

    @Override
    public Long aggregateId() {
        return saleId;
    }

    @Override
    public String eventType() {
        return EVENT_TYPE;
    }

    /**
     * Line-level snapshot carried with the event for consumers that need per-line detail.
     */
    public record Line(
            Integer lineNo,
            Long productId,
            BigDecimal quantity,
            BigDecimal taxableAmount,
            BigDecimal taxAmount,
            BigDecimal netAmount
    ) {
    }
}
