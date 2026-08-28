package com.none.erp.reporting.application.projection;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Reporting-LOCAL, minimal projection of an EPIC-D payment event payload
 * ({@code PaymentCaptured}/{@code PaymentRefunded}).
 *
 * <p>Defined now so the {@code PaymentMethodBreakdownProjector} skeleton compiles and its
 * math is unit-testable, but it stays inert on this base because the mapper does not yet parse
 * a payment payload (those events are not emitted until EPIC-D merges). It is reporting-owned
 * and minimal, so it will not collide with EPIC-D's own event classes.</p>
 */
public record PaymentEventReadModel(
        Long paymentId,
        Long storeId,
        LocalDate businessDate,
        String paymentMethod,
        BigDecimal amount
) {
}
