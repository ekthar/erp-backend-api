package com.none.erp.reporting.infrastructure.projection;

import com.none.erp.reporting.application.service.ReportingProjectionService;
import com.none.erp.reporting.domain.repository.ReportingOutboxSource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Scheduled worker that drives the reporting projection ingestion. On each cycle it finds the
 * orgs that have supported outbox events and, for each, applies the new events past that org's
 * ingestion cursor via {@link ReportingProjectionService}.
 *
 * <p>This is the trigger for the projection framework on THIS base. It reads the reporting-owned
 * outbox source (event-transport read) and its own cursor; it never reads operational tables.
 * The whole loop is idempotent: at-least-once outbox delivery and cursor-gated dispatch mean a
 * missed or repeated cycle cannot double-count. When EPIC-A/D land, in-process
 * {@code @TransactionalEventListener(AFTER_COMMIT)} handlers can dispatch envelopes directly and
 * this poller continues to backstop the outbox feed unchanged.</p>
 */
@Component
public class ReportingProjectionPoller {

    private static final Logger log = LoggerFactory.getLogger(ReportingProjectionPoller.class);

    private final ReportingProjectionService projectionService;
    private final ReportingOutboxSource outboxSource;
    private final boolean enabled;

    public ReportingProjectionPoller(
            ReportingProjectionService projectionService,
            ReportingOutboxSource outboxSource,
            @Value("${erp.reporting.projection.enabled:true}") boolean enabled) {
        this.projectionService = projectionService;
        this.outboxSource = outboxSource;
        this.enabled = enabled;
    }

    @Scheduled(fixedDelayString = "${erp.reporting.projection.fixed-delay-ms:5000}")
    public void pollAndProject() {
        if (!enabled) {
            return;
        }
        try {
            List<Long> organizations =
                    outboxSource.organizationsWithEvents(ReportingProjectionService.SUPPORTED_EVENT_TYPES);
            for (Long organizationId : organizations) {
                projectionService.projectForOrganization(organizationId);
            }
        } catch (RuntimeException exception) {
            // Never let a projection cycle kill the scheduler; the next cycle resumes from the cursor.
            log.error("Reporting projection cycle failed; will retry on the next cycle", exception);
        }
    }
}
