package com.none.erp.reporting.application.projection;

/**
 * Single-responsibility projector that materializes ONE domain event type into ONE
 * reporting-owned read model.
 *
 * <p>Projectors are discovered by Spring and injected as a {@code List} into the
 * {@link ProjectionDispatcher}, so a new read model is added purely by adding a new
 * projector bean: the framework itself never changes. Implementations MUST be
 * idempotent: each {@link #apply(ReportingEventEnvelope)} call upserts by natural key
 * (org + business date + dimension), so at-least-once redelivery and cursor-reset
 * replays yield exactly one net effect per distinct event.</p>
 */
public interface ReadModelProjector {

    /**
     * @return {@code true} if this projector handles the given event type. A single
     * envelope is dispatched to EVERY projector whose {@code supports} matches.
     */
    boolean supports(String eventType);

    /**
     * Applies the event to this projector's read model. Called only when
     * {@link #supports(String)} returned {@code true} for the envelope's event type.
     */
    void apply(ReportingEventEnvelope envelope);

    /**
     * @return a stable projection name used as the {@code reporting_projection_cursor}
     * key so each projector tracks its own last-applied outbox position.
     */
    String projectionName();

    /**
     * Removes ALL derived rows this projector owns for the given org, so a rebuild replay can
     * reconstruct them from zero. This is what makes the rebuild double-count-proof: the rebuild
     * clears exactly the projectors it is about to replay, derived from {@link #supports(String)},
     * rather than relying on a hand-maintained table list. Adding a new event-fed projector
     * therefore carries its own clear and cannot silently reintroduce a double-count.
     */
    void clear(Long organizationId);
}
