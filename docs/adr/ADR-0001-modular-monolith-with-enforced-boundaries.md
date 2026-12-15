# ADR-0001: Modular monolith with enforced boundaries

- **Status:** Accepted
- **Date:** 2026-09
- **Deciders:** Backend architecture team

## Context

The ERP is a single Spring Boot deployment (Java 25, jOOQ, single PostgreSQL schema) built
from ~30 business modules (`com.none.erp.<module>..`): sale, pricing, coupon, payment,
inventory, purchasing, accounting, tax, register, reporting, and so on. A modular monolith
was chosen over microservices for operational simplicity (single transaction boundary for
POS checkout, no distributed sagas), but that choice fails quickly if modules silently reach
into each other's tables and repositories — you end up with a distributed monolith's coupling
and a monolith's deployment, i.e. the worst of both.

The failure mode is real and was observed pre-EPIC-C: services queried sibling modules'
tables directly through sibling jOOQ repositories, making table schemas impossible to evolve
and module extraction impossible to plan.

## Decision

Keep the modular monolith, but make the boundaries **machine-enforced**, not conventionally
documented. Three complementary guards run as plain unit tests (no Spring context, no Docker)
under `src/test/java/com/none/erp/architecture/`:

1. **`ModuleBoundaryArchTest`** (ArchUnit):
   - No class may depend on another module's `..domain.repository..` or
     `..infrastructure.persistence..`. Cross-module access must go through the owning
     module's `..application.service..` facade or its `..contract..` port.
   - Module slices must be free of dependency cycles (only the exact documented
     consumer→owner edges of ADR-0002 are suppressed, so a new cycle still fails).
   - Presentation is a leaf layer and may not touch `..infrastructure.persistence..` —
     controllers go through application services only.
2. **`TableOwnershipBoundaryTest`** (+ `TableReferenceAnalyzer`, `OwnershipMap`, `Allowlist`):
   every table referenced in module code must be claimed in
   `src/test/resources/architecture/module-table-ownership.properties`, and any cross-module
   table reference must be allowlisted in `module-table-boundary-allowlist.properties`.
   A cross-module **write** is only tolerated by an explicit `module.table.write` entry;
   a bare read allowance can never silently permit a write.
3. **Shared reference tables** (`stores`, `warehouses`, `organizations`) are readable by all
   modules by design — multi-tenant scoping needs them (see ADR-0003).

Authorization is enforced at the presentation layer: every endpoint carries
`@PreAuthorize("hasAuthority('<resource>:<action>')")`, and permission codes are seeded by
Flyway migrations (`V*__seed_*_permissions.sql`).

### Checklist: adding a new module

1. **Package layout** — create `com.none.erp.<module>` with exactly these subpackages:
   - `application/dto` — request/response records;
   - `application/service` — use-case services (thin public facade + single-responsibility
     collaborators, e.g. see the PricingService/SaleService splits);
   - `application/contract/impl` (if the module consumes another module) — implement the
     foreign `*Contract` interface, never import foreign internals;
   - `contract` — the `*Contract` interface this module exposes to other modules;
   - `domain/model`, `domain/repository` (port), `domain/exception`;
   - `infrastructure/persistence/jooq` — jOOQ implementations of the domain ports;
   - `presentation/rest` — controllers with `@PreAuthorize` on every method, plus an
     exception handler;
   - `event` — outbound domain events (and AFTER_COMMIT listeners if inbound, see ADR-0004).
2. **Contract** — if any other module needs this module's data, define the port in
   `contract/` and document it; consumers inject the interface, never the implementation.
3. **Table registration** — add every table the module owns to
   `module-table-ownership.properties` (`table=module`). The build fails if module code
   references an unclaimed table.
4. **Allowlist process** — if the module must read (or, exceptionally, write) another
   module's table, add an entry to `module-table-boundary-allowlist.properties` with a
   reason naming the owning epic, and (for package-level dependencies) an entry to
   `ALLOWED_INTERNAL_EDGES` in `ModuleBoundaryArchTest`. Both are review gates: a new entry
   requires the epic name and a pruning plan (ADR-0002).
5. **Permission seed migration** — a Flyway migration seeding the new permission codes
   (e.g. `V999__seed_<module>_permissions.sql`), so `@PreAuthorize` authorities exist before
   the first deploy that uses them.
6. **`@PreAuthorize` requirement** — every controller method declares
   `hasAuthority('<resource>:<action>')`; no unauthenticated endpoints outside auth.
7. **Test requirements** — unit tests for services (plain Mockito, no Spring context);
   the module is automatically covered by the three architecture guards above.

## Consequences

- **Positive:** schemas evolve per-module; extraction to services later is a mechanical
  exercise on the contract interfaces; new violations fail `mvn test` with an actionable
  message naming the edge and the escape hatch.
- **Negative:** legitimate integration sometimes needs a contract indirection that feels
  ceremonial for a single table lookup; the two `.properties` allowlists and the edge set
  need curation (ADR-0002) or they rot into dumping grounds.
- **Neutral:** strict whole-app layering (application→domain→infrastructure) is deliberately
  *not* asserted yet; infrastructure legitimately depends on domain ports/entities, and the
  remaining debt is tracked in the FEAT-C findings rather than ignored.
