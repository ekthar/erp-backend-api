# Architecture Decision Records

Decisions that shape this codebase. ADRs are immutable once accepted: supersede them with a
new record rather than editing history.

| ADR | Title | Status |
|-----|-------|--------|
| [ADR-0001](ADR-0001-modular-monolith-with-enforced-boundaries.md) | Modular monolith with enforced boundaries | Accepted |
| [ADR-0002](ADR-0002-tolerated-cross-module-edges.md) | Tolerated cross-module edges (allowlists) | Accepted |
| [ADR-0003](ADR-0003-shared-schema-multitenancy.md) | Shared-schema multitenancy | Accepted |
| [ADR-0004](ADR-0004-accounting-posting-architecture.md) | Accounting posting architecture | Accepted |
| [ADR-0005](ADR-0005-transactional-outbox-and-read-model-projections.md) | Transactional outbox + read-model projections | Accepted |

## Reading order

1. ADR-0001 first — it explains the module layout and the guard rails every other decision lives inside.
2. ADR-0002 — the documented exceptions to those guard rails.
3. ADR-0003 — the tenancy model that every table and query must respect.
4. ADR-0004 / ADR-0005 — the two cross-module event/posting flows that tie the modules together.
