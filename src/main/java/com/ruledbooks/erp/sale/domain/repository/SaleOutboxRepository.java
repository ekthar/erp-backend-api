package com.ruledbooks.erp.sale.domain.repository;

import java.time.OffsetDateTime;

public interface SaleOutboxRepository {
    void append(Long organizationId, String aggregateType, Long aggregateId,
                String eventType, int eventVersion, String payload, OffsetDateTime occurredAt);
}
