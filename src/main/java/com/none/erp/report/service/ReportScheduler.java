package com.none.erp.report.service;

import com.none.erp.report.domain.SavedReportDefinition;

/**
 * Documented seam for scheduled report delivery. A saved definition may carry a
 * {@code scheduleCron} expression ({@link SavedReportDefinition#scheduleCron()});
 * an implementation of this interface would, on each due tick, execute the
 * definition via {@link ReportExecutionService} and deliver the rendered output
 * (e.g. email / object storage / outbox event).
 *
 * <p>This is intentionally a SEAM, not a worker: the engine defines the contract
 * and the schedule field, but no polling scheduler is wired on this base. A real
 * implementation should be an opt-in bean guarded by an {@code enabled} property
 * (mirroring {@code OutboxRelay}'s {@code erp.outbox.relay.enabled} switch and
 * its {@code @Scheduled} cadence) so it never runs unless deliberately turned on.
 * Keeping it a clean seam avoids shipping a half-built scheduler.
 */
public interface ReportScheduler {

    /**
     * Execute and deliver a scheduled saved definition. Implementations decide the
     * delivery channel; the engine only guarantees the definition is validated and
     * run through the same execution path as interactive runs.
     */
    void runScheduled(SavedReportDefinition definition);
}
