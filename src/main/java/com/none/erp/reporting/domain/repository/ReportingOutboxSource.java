package com.none.erp.reporting.domain.repository;

import java.time.OffsetDateTime;
import java.util.List;

/**
 * Reporting-OWNED read port over the transactional outbox, used to FEED the projection
 * framework. This is the reporting module's single, documented coupling to the event
 * TRANSPORT ({@code outbox_events}): it reads the event rows (metadata + payload JSON) and
 * never touches an operational table. The payload string is the event source, so this is an
 * event-transport read, NOT an operational cross-module read.
 */
public interface ReportingOutboxSource {

    /** A raw outbox row projected to exactly the fields the reporting mapper needs. */
    record OutboxRow(
            Long id,
            Long organizationId,
            String aggregateType,
            Long aggregateId,
            String eventType,
            String payload,
            OffsetDateTime occurredAt
    ) {
    }

    /**
     * Fetches up to {@code limit} outbox rows with id greater than {@code afterId}, ordered by
     * id ascending, restricted to {@code eventTypes}. When {@code organizationId} is non-null the
     * rows are scoped to that tenant; a null org means all tenants (superadmin / global poll).
     */
    List<OutboxRow> fetchAfter(Long organizationId, long afterId, List<String> eventTypes, int limit);

    /** @return the distinct organization ids that have at least one row of the given event types. */
    List<Long> organizationsWithEvents(List<String> eventTypes);
}
