# Flyway Migrations — Versioning Convention

This directory holds the entire Flyway migration chain for the ERP backend.
Read this before adding a new migration.

## Versioning scheme

| Version range | Meaning |
|---|---|
| `V1__` … `V97__` | Core ERP schema and the original feature set (catalog, inventory, sales, customers, security, outbox, …). |
| `V500__` … | Later epics layered on top of the core schema (imports, e-invoice, two-factor, reporting read-models, synchronization, accounting, …). |

The `V98__`–`V499__` range is **intentionally unused**. When the project moved
past the core epics, the numbering jumped to `V500+` so that large feature
migrations were clearly grouped apart from the original schema without
re-baselining history. Do **not** start back-filling `V98`–`V499`; keep adding
new migrations in the next free `V5xx`/`V6xx` slot.

## Rules for new migrations

1. **Never edit or re-order an already-applied migration.** Append a new
   `V<n+1>__` file instead (or the next free `V5xx` slot). Existing checksums
   are validated by CI.
2. Use the highest existing version + 1 (check the directory listing; if the
   highest is `V528`, the next is `V529`).
3. Each migration must be **idempotent / re-runnable where reasonable** and
   must not rely on rows seeded by a later migration.
4. Remember that a `beforeEachMigrate` SQL callback runs before **every**
   migration (see the `db/callback` configuration) to keep role/permission
   data-scope defaults consistent — new migrations do not need to repeat that
   logic.
5. Add a short comment header describing what the migration does, matching the
   style of the surrounding files.

## Verification

The CI workflow checks that migration versions are unique before running the
suite, and `ErpBackendApplicationTests` applies the full chain against a fresh
PostgreSQL 16 Testcontainers instance on every run.
