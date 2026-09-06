# ADR-0003: Shared-schema multitenancy

- **Status:** Accepted
- **Date:** 2026-09

## Context

The product serves many organizations (retail chains) on one PostgreSQL database. Tenant
isolation had to work for every module without per-module discipline, had to support both
org-wide and store-level operations (POS registers belong to stores), and had to let a
support/super-admin role operate across tenants for onboarding and troubleshooting.

Alternatives considered:

- **Schema-per-tenant:** strong isolation, but jOOQ's generated schema is compile-time
  fixed; N schemas means N migration runs, connection-pool routing complexity, and
  cross-tenant reporting/aggregation (a core reporting requirement, EPIC-F/G) becomes
  federated queries. Rejected.
- **Database-per-tenant:** operationally heaviest; rejected for the same reasons plus
  connection limits.
- **Shared schema with discriminator:** chosen. One schema, one migration history, trivial
  cross-tenant analytics for privileged roles, isolation enforced in code.

## Decision

**Every tenant-owned table carries an `organization_id` discriminator column**, and all
reads and writes are scoped through the authenticated context — never through request
parameters.

1. **JWT-driven context.** `JwtAuthenticationFilter` authenticates the request and populates
   `CurrentUserContext` (a `ThreadLocal` holder) with `userId`, `organizationId`, role
   codes, and the optional active store id. Services read tenancy only from this context:
   - write paths use `CurrentUserContext.getCurrentOrganizationId()` and fail with
     `MissingOrganizationContextException` when absent (`organizationId()`-style helpers);
   - read/search paths use `CurrentUserContext.getEffectiveOrganizationId()`.
2. **Data-scope filtering.** `DataScopeEvaluator` (shared) translates the user's
   `DataScopeType` (ALL / ORGANIZATION / SELF-style scopes resolved from `data_scopes`) into
   a jOOQ `Condition` over the entity's `organization_id` / `store_id` / `created_by` /
   `assigned_to` fields, so row-level scoping is composable into any repository query
   instead of being re-implemented per module.
3. **Why not schema-per-tenant:** beyond the operational cost above, the reporting module's
   read models and the register day-report aggregates are explicitly cross-org for
   super-admins; a shared schema keeps those as plain SQL.
4. **Super-admin escape hatch contract.** Roles carrying `ROLE_SUPER_ADMIN` (see
   `SecurityConstants`) are the only cross-tenant escape:
   - `CurrentUserContext.getEffectiveOrganizationId()` returns `null` for super-admins, and
     repositories treat a `null` effective org as "no tenant filter" on read/search paths
     only;
   - write paths never accept a `null` organization — they always use
     `getCurrentOrganizationId()`, so even super-admin writes are stamped to an explicit org;
   - there is no API to impersonate an org without authenticating into it; scoping is
     widen-read, never weaken-write.

## Consequences

- **Positive:** tenant isolation is one idiom, testable per repository, and the arch guards
  mean no module can bypass the context by reading `organization_id` from DTOs; adding a
  tenant-scoped entity is mechanical (`organization_id` column + context-scoped repository).
- **Negative:** every query must remember the discriminator — a missing filter is not caught
  by the type system. Mitigations: repository helpers in each module take `organizationId`
  as an explicit first parameter (visible in code review), and the effective-vs-required
  split makes accidental super-admin leakage on writes impossible.
- **Neutral:** `ThreadLocal` context requires request-scoped cleanup (`CurrentUserContext.clear()`
  in filters/tests) and is incompatible with unmanaged worker threads — async work must
  propagate the context explicitly or re-derive it from persisted data (see ADR-0004's
  event payloads carrying `organizationId`).
