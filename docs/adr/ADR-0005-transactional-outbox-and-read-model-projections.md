# ADR-0005: Transactional outbox + read-model projections

- **Status:** Accepted
- **Date:** 2026-09

## Context

Two problems needed one solution:

1. **Reliable integration events.** Business state changes (sale completed, payment
   captured, purchase received) must reach other modules and, eventually, external
   consumers. Publishing to a broker inside the DB transaction is unsafe (the business
   commit can roll back after the publish — phantom events), and publishing after commit
   loses events on crash.
2. **Read models for reporting.** The reporting module (EPIC-F) must build
   `reporting_daily_sales_summary`, `reporting_sales_by_product`, `reporting_tax_summary`,
   `reporting_payment_method_breakdown`, and `reporting_inventory_valuation_snapshot` from
   operational data without heavy queries landing on the POS checkout path, and without the
   reporting module reading operational tables wholesale (only its allowlisted source reads,
   ADR-0002).

## Decision

**Write-side: the transactional outbox.** Services that change business state append an
event row to `outbox_events` (owned by the `outbox` module, `OutboxEventAppender` /
module-local repositories such as `SaleOutboxRepository`) **in the same transaction** as the
state change. The atomic commit is the delivery guarantee: no state change without its
event, no event without its state change.

**Relay: at-least-once with backoff and dead-lettering.** `OutboxRelay`
(`outbox/application/service`) runs on a schedule and:

- claims unpublished events as `PROCESSING` with `FOR UPDATE SKIP LOCKED`, so multiple app
  instances never publish the same event concurrently, with stale claims (crashed worker)
  recovered after the claim timeout;
- publishes each event through the `OutboxMessagePublisher` port — the production
  implementation is `RedisStreamOutboxMessagePublisher` (Redis Streams as the transport);
- on failure reschedules into transient `FAILED` with exponential capped backoff
  (`OutboxBackoffPolicy`, `next_attempt_at`);
- after `maxAttempts` moves the event to terminal `DEAD_LETTER`, capturing the last error
  for inspection and manual re-drive (`OutboxAdminService` / admin endpoints).

Delivery is therefore **at-least-once**: consumers deduplicate on the `eventId` stream
field. Statuses: `PENDING → PROCESSING → PUBLISHED | FAILED → DEAD_LETTER`.

**Read-side: cursor-gated projection workers.** The reporting module never receives events
in-process for its projections; it drains the outbox independently:

- `ReportingOutboxSource` (reporting-owned read over the outbox transport) finds orgs with
  supported events;
- `ReportingProjectionPoller` runs per cycle and, for each org, applies new events past that
  org's `reporting_projection_cursor` via `ReportingProjectionService`, mapping outbox
  payloads to `SaleCompletedReadModel`-style projections (`ReportingOutboxEventMapper`) and
  upserting through `JooqReportingReadModelRepository`;
- the loop is idempotent by construction: at-least-once delivery + cursor gating means a
  missed or repeated cycle cannot double-count;
- the projection framework is feature-flagged (`erp.reporting.projection.enabled`).

Because the reporting side consumes the *outbox* rather than operational tables, the poller
remains a permanent backstop even after EPIC-A/D introduce in-process
`@TransactionalEventListener(AFTER_COMMIT)` dispatch for other consumers.

## Consequences

- **Positive:** exactly the guarantees a monolith needs as it grows — atomic state+event
  writes, broker delivery without 2PC, replayable history in `outbox_events`, and reporting
  that never contends with checkout. Cross-module posting (ADR-0004) uses the same events,
  so "did the books get posted" is answerable from one table.
- **Negative:** at-least-once pushes deduplication onto every consumer (eventId); the relay
  adds a small poll latency to event delivery; `DEAD_LETTER` rows are a manual-ops surface
  that needs attention in runbooks.
- **Neutral:** the outbox table is shared infrastructure (`outbox_events=outbox` in the
  ownership map); module-local append ports (like `SaleOutboxRepository`) write to it inside
  their own transactions under the `sale.outbox_events.write` table allowlist entry.
