package com.none.erp.reporting.application.projection;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Dispatches a {@link ReportingEventEnvelope} to every registered {@link ReadModelProjector}
 * whose {@link ReadModelProjector#supports(String)} matches the envelope's event type.
 *
 * <p>The dispatcher holds ALL projectors as a constructor-injected {@code List}, so new
 * read models are added by simply registering a new projector bean; this class never
 * changes. Dispatch is triggered on THIS base from the outbox projection poller
 * ({@code ReportingProjectionPoller}) and from the {@code ReadModelRebuildService} replay
 * path. Once EPIC-A/D land, in-process {@code @TransactionalEventListener(AFTER_COMMIT)}
 * handlers can build an envelope and call {@link #dispatch(ReportingEventEnvelope)} too,
 * with no change to the framework.</p>
 */
@Component
public class ProjectionDispatcher {

    private static final Logger log = LoggerFactory.getLogger(ProjectionDispatcher.class);

    private final List<ReadModelProjector> projectors;

    public ProjectionDispatcher(List<ReadModelProjector> projectors) {
        this.projectors = List.copyOf(projectors);
    }

    /**
     * Applies the envelope to every matching projector. A projector failure is logged and
     * rethrown so the caller (poller/replay) can decide on retry/cursor handling; the
     * projectors themselves are idempotent, so a retried dispatch is safe.
     */
    public void dispatch(ReportingEventEnvelope envelope) {
        if (envelope == null || envelope.eventType() == null) {
            return;
        }
        for (ReadModelProjector projector : projectors) {
            if (projector.supports(envelope.eventType())) {
                log.debug("Dispatching {} (outboxEventId={}) to projector {}",
                        envelope.eventType(), envelope.outboxEventId(), projector.projectionName());
                projector.apply(envelope);
            }
        }
    }

    /** @return an immutable view of the registered projectors (used by the poller for cursor tracking). */
    public List<ReadModelProjector> projectors() {
        return projectors;
    }
}
