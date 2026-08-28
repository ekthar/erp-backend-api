package com.none.erp.reporting.application.service;

import com.none.erp.reporting.application.projection.ProjectionDispatcher;
import com.none.erp.reporting.application.projection.ReadModelProjector;
import com.none.erp.reporting.domain.repository.ReportingReadModelRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Idempotent rebuild/backfill path for the reporting read models.
 *
 * <p>OPERATIONAL PROCEDURE: to rebuild a tenant's read models, call
 * {@link #rebuild(Long)} (or the guarded {@code POST /api/v1/reports/read/rebuild} endpoint).
 * It (1) clears the tenant's derived rows for EVERY read model that is fed by the events about
 * to be replayed, and (2) resets the tenant's ingestion cursor to 0. It then REPLAYS the tenant's
 * supported outbox history from the beginning by draining {@link ReportingProjectionService}
 * batches in a loop until a cycle applies zero rows (each cycle applies at most one
 * {@code DEFAULT_BATCH_SIZE} batch and advances the cursor, so the loop terminates once the whole
 * backlog is consumed). Because every projector is an idempotent natural-key accumulation and both
 * the rows and the cursor were reset, the full drain reconstructs the read models EXACTLY, WITHOUT
 * ever reading an operational table (the outbox payload is the only source). This is why the
 * rebuild is safe to run at any time.</p>
 *
 * <p>DOUBLE-COUNT SAFETY (why the clear-set is derived, not hand-maintained): the replay
 * re-dispatches every supported outbox row to EVERY projector whose
 * {@link ReadModelProjector#supports(String)} matches, and those projectors accumulate deltas on
 * conflict. So the set of tables that must be cleared before a replay is exactly the set of
 * projectors that will fire during the replay. Rather than couple the rebuild to a static table
 * list (which a newly added SALE_COMPLETED-fed projector could silently break, reintroducing a
 * double-count), we derive the clear-set from the projectors themselves: for each event type in
 * {@link ReportingProjectionService#SUPPORTED_EVENT_TYPES} we clear every matching projector via
 * {@link ReadModelProjector#clear(Long)}. Adding a new event-fed projector therefore carries its
 * own clear automatically.</p>
 *
 * <p>The rebuild reuses the {@code reports:read} scope (see V521 header): it is an org-scoped
 * reporting-admin action that stays within the reporting read domain, so no distinct
 * {@code reports:rebuild} permission is introduced.</p>
 */
@Service
public class ReadModelRebuildService {

    private final ProjectionDispatcher dispatcher;
    private final ReportingReadModelRepository readModelRepository;
    private final ReportingProjectionService projectionService;

    public ReadModelRebuildService(ProjectionDispatcher dispatcher,
                                   ReportingReadModelRepository readModelRepository,
                                   ReportingProjectionService projectionService) {
        this.dispatcher = dispatcher;
        this.readModelRepository = readModelRepository;
        this.projectionService = projectionService;
    }

    /**
     * Rebuilds every read model fed by the replayed outbox events for the given org: it clears the
     * derived rows of exactly those projectors (derived from the supported event types), resets the
     * ingestion cursor, and replays the FULL outbox history by draining projection batches until a
     * cycle applies zero rows. Because projectors are idempotent and both rows and cursor were
     * reset, the read models are reconstructed exactly with no double-count and no operational
     * cross-read, regardless of how many events exceed a single {@code DEFAULT_BATCH_SIZE} batch.
     *
     * @return the total number of outbox events replayed across all batches.
     */
    @Transactional
    public int rebuild(Long organizationId) {
        if (organizationId == null) {
            throw new IllegalArgumentException("A target organization id is required to rebuild reporting read models");
        }
        // Clear exactly the projections that the replay will re-accumulate, derived from the
        // projectors that support the replayed event types (so no static table list can drift).
        for (ReadModelProjector projector : projectorsFedByReplay()) {
            projector.clear(organizationId);
        }
        // Reset the ingestion cursor so the replay reprocesses the full outbox history from zero.
        readModelRepository.resetCursor(organizationId, ReportingProjectionService.INGESTION_CURSOR);
        // Drain the whole backlog synchronously: each cycle applies at most one batch and advances
        // the cursor, so we loop until a cycle returns zero rows. This makes the rebuild EXACT even
        // for tenants whose history exceeds a single batch (the loop is bounded because a non-empty
        // batch always advances the cursor, and an empty batch terminates it).
        int totalReplayed = 0;
        int applied;
        do {
            applied = projectionService.projectForOrganization(organizationId);
            totalReplayed += applied;
        } while (applied > 0);
        return totalReplayed;
    }

    /**
     * @return the distinct projectors that will fire during a replay of
     * {@link ReportingProjectionService#SUPPORTED_EVENT_TYPES}. This is exactly the clear-set:
     * every read model that would otherwise be double-counted by the replay.
     */
    private List<ReadModelProjector> projectorsFedByReplay() {
        return dispatcher.projectors().stream()
                .filter(p -> ReportingProjectionService.SUPPORTED_EVENT_TYPES.stream().anyMatch(p::supports))
                .toList();
    }
}
