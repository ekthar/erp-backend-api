package com.none.erp.reporting.application.service;

import com.none.erp.reporting.application.projection.ProjectionDispatcher;
import com.none.erp.reporting.application.projection.ReportingEventEnvelope;
import com.none.erp.reporting.application.projection.ReportingOutboxEventMapper;
import com.none.erp.reporting.domain.repository.ReportingOutboxSource;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Ingestion service that maps transactional-outbox rows into reporting-owned envelopes and
 * dispatches them through the {@link ProjectionDispatcher} to every matching projector.
 *
 * <p>Idempotency/resumability is provided by a per-org {@code reporting_projection_cursor}
 * row named {@link #INGESTION_CURSOR}, plus a transaction-scoped advisory lock on that
 * (org, projection) taken at the start of each ingestion transaction so the cursor-gated
 * dispatch stays safe under a horizontally scaled (multi-instance) poller: two instances that
 * both find the same org cannot read the same cursor and dispatch the same outbox rows
 * concurrently, so the accumulating upserts never double-count. Because ALL currently-active projectors are fed by the
 * SAME event stream (SALE_COMPLETED) and are themselves idempotent by natural-key upsert, a
 * single ingestion cursor per org is used to advance all of them together: this keeps replay
 * simple and correct (resetting the one cursor replays the whole feed). Each projector still
 * exposes its own {@code projectionName()} so a future split into per-projector cursors needs
 * no interface change.</p>
 *
 * <p>The mapper reads only the outbox row shape (documented event-transport read); no operational
 * table is touched here.</p>
 */
@Service
public class ReportingProjectionService {

    /** Cursor name for the shared outbox->read-model ingestion position (per org). */
    public static final String INGESTION_CURSOR = "outbox_ingestion";

    /** Event types the reporting projectors consume today. Extend as A/D events land. */
    public static final List<String> SUPPORTED_EVENT_TYPES = List.of(ReportingOutboxEventMapper.SALE_COMPLETED);

    private static final int DEFAULT_BATCH_SIZE = 200;

    private final ReportingOutboxSource outboxSource;
    private final ReportingOutboxEventMapper mapper;
    private final ProjectionDispatcher dispatcher;
    private final ReportingReadModelRepository readModelRepository;

    public ReportingProjectionService(ReportingOutboxSource outboxSource,
                                      ReportingOutboxEventMapper mapper,
                                      ProjectionDispatcher dispatcher,
                                      ReportingReadModelRepository readModelRepository) {
        this.outboxSource = outboxSource;
        this.mapper = mapper;
        this.dispatcher = dispatcher;
        this.readModelRepository = readModelRepository;
    }

    /**
     * Applies all new supported outbox events for a single org, advancing the ingestion cursor
     * as it goes. Runs in one transaction so read-model writes and the cursor advance commit
     * atomically; a crash mid-batch simply reprocesses from the last committed cursor (safe
     * because projectors are idempotent).
     *
     * @return the number of outbox rows applied in this run.
     */
    @Transactional
    public int projectForOrganization(Long organizationId) {
        // Serialize concurrent ingestion cycles for this (org, projection) before reading the
        // cursor, so a multi-instance poller cannot dispatch the same rows twice. The lock is
        // transaction-scoped and released on commit/rollback.
        readModelRepository.lockProjectionCursor(organizationId, INGESTION_CURSOR);
        long cursor = readModelRepository.currentCursor(organizationId, INGESTION_CURSOR);
        List<ReportingOutboxSource.OutboxRow> rows =
                outboxSource.fetchAfter(organizationId, cursor, SUPPORTED_EVENT_TYPES, DEFAULT_BATCH_SIZE);
        long lastId = cursor;
        for (ReportingOutboxSource.OutboxRow row : rows) {
            dispatcher.dispatch(toEnvelope(row));
            lastId = row.id();
        }
        if (lastId > cursor) {
            readModelRepository.advanceCursor(organizationId, INGESTION_CURSOR, lastId);
        }
        return rows.size();
    }

    private ReportingEventEnvelope toEnvelope(ReportingOutboxSource.OutboxRow row) {
        return mapper.toEnvelope(row.id(), row.organizationId(), row.eventType(),
                row.aggregateType(), row.aggregateId(), row.occurredAt(), row.payload());
    }
}
