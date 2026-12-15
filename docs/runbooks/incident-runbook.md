# Incident Runbook — erp-backend

First-response playbook. Dashboard: **ERP Backend (Spring Boot / Micrometer)** (`grafana/erp-backend-dashboard.json`); alerts defined in `grafana/alerting-rules.yaml`. App config lives in `src/main/resources/application.properties` (profile `prod` overrides in `application-prod.properties`).

Postgres 16 runs as service `postgres` (container `erp-postgres` in dev compose); Redis 7 as `erp-redis`.

---

## 1. App 5xx spike

**Alert:** `ErpBackend5xxRateHigh` (5xx / total > 1% for 5m).

1. **Triage in 2 minutes.**
   - Grafana "HTTP request rate by uri and status" — is it one `uri` or everything? One uri = a handler or migration issue; everything = infra (DB, Redis, deploy).
   - Grafana "HikariCP connections" + "JVM heap used vs max" — pool exhaustion and GC thrash produce blanket 5xx.
   - Correlate with the last deploy: `kubectl rollout history deployment/erp-backend` (or release log). A deploy at incident start = immediate candidate for rollback.
2. **Grab concrete errors from logs.** With OTLP tracing export enabled (`OTLP_TRACING_ENABLED=true`), log lines carry `[erp-backend,traceId,spanId]` (`logging.pattern.correlation` in application.properties) — grep by traceId, not just by exception:
   ```bash
   kubectl logs deploy/erp-backend --since=15m | grep -E "ERROR|Exception" | head -50
   ```
3. **Known causes and actions:**
   - **Flyway migration failed on deploy** → pod crash-loops on boot. See section 5 before touching anything.
   - **Hikari pool exhaustion** (`hikaricp_connections_pending > 0`, `connection is not available` in logs) → section 2.
   - **Redis down** → section 3 (note: rate limiting fails *open*, so Redis alone does not cause 5xx — but login lockout lookups might, depending on the auth path).
   - **Downstream integration** (Razorpay, ClearTax, SES) — these are feature-flagged off unless enabled (`payments.razorpay.enabled`, `tax.einvoice.cleartax.enabled`, `communications.email.enabled`); if recently enabled, check provider status pages.
4. **Rollback if a deploy is implicated and no data-migration fix is needed:**
   ```bash
   kubectl rollout undo deployment/erp-backend
   ```
   Caution: if the failed deploy's Flyway migration *succeeded* (applied, recorded in `flyway_schema_history`), rolling back the app but not the DB is fine — older app code must be compatible with the newer schema. If the migration *failed*, see section 5.
5. If unresolved in 30 min: page secondary, capture `jstack` + heap dump before any restart (`kubectl exec ... -- jcmd 1 GC.heap_dump /tmp/heap.hprof`), then restart pods as a last resort.

---

## 2. DB pool exhaustion

**Alert:** `ErpBackendHikariPendingConnections` (`hikaricp_connections_pending > 5` for 5m). Pool cap = `spring.datasource.hikari.maximum-pool-size` (env `DB_POOL_MAX`, default 20); connection wait budget 30 s (`spring.datasource.hikari.connection-timeout`); leaked-connection stack traces are logged after 60 s (`leak-detection-threshold`).

1. **Confirm on the dashboard:** "HikariCP connections (active/idle/pending)" and "pool utilization". Active pinned at max with pending > 0 = exhaustion.
2. **Find what holds the connections** — long-running queries on the DB:
   ```sql
   SELECT pid, now() - query_start AS running_for, state, wait_event_type, wait_event,
          left(query, 120) AS query
   FROM pg_stat_activity
   WHERE state <> 'idle' AND datname = 'my_erp_app'
   ORDER BY running_for DESC
   LIMIT 20;

   -- waiting-for-lock chains
   SELECT blocked.pid AS blocked_pid, left(blocked.query,80) AS blocked_query,
          blocking.pid AS blocking_pid, left(blocking.query,80) AS blocking_query
   FROM pg_catalog.pg_locks bl
   JOIN pg_stat_activity blocked ON blocked.pid = bl.pid
   JOIN pg_catalog.pg_locks kl ON kl.locktype = bl.locktype
        AND kl.relation IS NOT DISTINCT FROM bl.relation
        AND kl.pid <> bl.pid AND kl.granted
   JOIN pg_stat_activity blocking ON blocking.pid = kl.pid
   WHERE NOT bl.granted;
   ```
3. **Decide:**
   - **One runaway query / locked table** → `SELECT pg_cancel_backend(<pid>);` (gentle), then `pg_terminate_backend(<pid>);` if it survives. App connections then free up; do not restart the app first.
   - **App-side leak** → grep logs for `connection leak detection` (the 60 s threshold prints the acquiring stack trace — that trace is the fix's location).
   - **Genuine traffic growth** with no slow query → *do not* casually raise `DB_POOL_MAX`; every replica's pool must fit inside Postgres `max_connections` (rule of thumb: total pool connections across replicas + admin slots < max_connections × 0.8). Coordinate with whoever owns the DB sizing.
4. **After recovery:** check Grafana "JVM thread count" — a spike that didn't come down suggests the pool timeout left threads stuck.

---

## 3. Redis down

**Alert:** none of the API's availability depends on Redis being up — **the limiter fails open** by design (see the `ApiRateLimitFilter` note in application.properties and `app.rate-limit.enabled=true` in application-prod.properties).

1. **Confirm the degradation, not an outage mindset:** the API keeps serving; what is lost is
   - **rate limiting** (429 protection off — watch for abusive-client spikes on the "429 rate-limited requests" and request-rate panels; a retry storm can then hit the DB),
   - **login lockout counters** (`security.login.max-attempts=5`, `security.login.attempt-window-seconds=900`, `security.login.lock-seconds=900` — lockouts can't be counted or enforced, so brute-force protection is degraded),
   - **outbox relay stream publication** (`erp.outbox.relay.stream-key=erp:outbox:events`) — events stay `PENDING` in `outbox_events` (Postgres, durable) and drain after Redis returns. Do not try to "help" by clearing them.
2. **Check Redis:**
   ```bash
   docker exec erp-redis redis-cli ping
   kubectl logs deploy/redis --since=10m        # or the managed-redis console in prod
   redis-cli info memory | head -20             # OOM? maxmemory hit?
   redis-cli info clients
   ```
   Connection settings the app uses: `spring.data.redis.timeout=6000ms`, `connect-timeout=2000ms` — if Redis is flapping, app logs will show timeouts every few seconds, not hard failures.
3. **Fix or fail over** the Redis instance. If it's a compose dev env: `docker compose restart redis`.
4. **After Redis returns:** verify the outbox drains (section 4) and re-enable/verify rate limiting by watching 429s appear again for an over-budget client.
5. **During the outage, if abuse starts:** as an emergency brake you can temporarily drop `app.rate-limit.requests-per-minute` is pointless (no Redis) — instead block at the ingress/WAF layer. Communicate degraded mode to the team: *degraded but up*.

---

## 4. Outbox relay backlog

Relay config (application.properties): `erp.outbox.relay.enabled=true`, `fixed-delay-ms=5000`, `batch-size=100`, `max-attempts=8`, `claim-timeout-seconds=300`, `stream-key=erp:outbox:events`. Lifecycle: `PENDING → PROCESSING → PUBLISHED`, with `FAILED` retries and `DEAD_LETTER` after attempts are exhausted (see `OutboxEventStatus`).

1. **Measure the backlog:**
   ```sql
   SELECT status, count(*), min(created_at) AS oldest
   FROM outbox_events
   GROUP BY status
   ORDER BY count(*) DESC;
   -- Backlog = PENDING + FAILED (and stuck PROCESSING older than claim-timeout-seconds).
   ```
2. **Diagnose:**
   - All `PENDING`, none moving → relay not running: `erp.outbox.relay.enabled` false? Is Redis up (relay publishes to the `erp:outbox:events` stream — section 3)? Check relay logs for exceptions.
   - `PROCESSING` rows older than `claim-timeout-seconds` (300 s) → a relay crashed mid-claim; claims expire and rows are reclaimed — wait one claim timeout before intervening.
   - `FAILED` with attempts < `max-attempts` (8) → transient (Redis down, downstream slow); it self-retries.
   - `DEAD_LETTER` → terminal; needs a root cause, not a blind re-drive. Inspect the event payload and the consumer side.
3. **Restarting / speeding the relay** (per-incident, via env override on the deployment — the property keys are the source of truth):
   ```bash
   # temporarily disable (freeze draining during a downstream incident)
   ERP_OUTBOX_RELAY_ENABLED=false   # → erp.outbox.relay.enabled
   # drain faster once the downstream recovers (scale with care: batch-size × frequency)
   ERP_OUTBOX_RELAY_FIXED_DELAY_MS=1000
   ERP_OUTBOX_RELAY_BATCH_SIZE=500
   ```
   There is no separate "restart the relay" switch beyond the pod: `kubectl rollout restart deployment/erp-backend` restarts the relay worker with the app.
4. **Re-driving dead letters** is an administrative action (`DEAD_LETTER → PENDING`) — only after the root cause is fixed; a naive reset re-injects a poison event up to 8 more times.
5. **Standing gap:** there is no Micrometer metric for backlog depth yet. The dashboard panel "Outbox relay backlog (metric to be registered)" documents the metric to add (`erp.outbox.backlog` gauge); until then, alert via a SQL check or the above query in a scheduled probe.

---

## 5. Flyway failed migration

Strict posture in this repo: `spring.flyway.enabled=true`, `spring.flyway.out-of-order=false` (both base and prod), `baseline-on-migrate=false` — a failed migration blocks every subsequent boot.

1. **Read the failure, don't guess:**
   ```sql
   SELECT installed_rank, version, description, script, success, installed_on
   FROM flyway_schema_history
   WHERE NOT success
   ORDER BY installed_rank;
   ```
   And the app log — Flyway prints the exact statement that failed.
2. **Understand Postgres transactional DDL:** in Postgres, a versioned migration runs in a transaction — **on failure its DDL is rolled back automatically**. So the schema is *not* half-migrated; there is usually nothing to hand-clean in the database. Do **not** manually `DELETE FROM flyway_schema_history` — that is the classic way to desynchronize history from reality and make repair impossible.
3. **Safe repair paths:**
   - **Bad SQL in the migration file** (syntax, missing table, typo): fix the SQL, and because the version was never applied, it is safe to correct the *same file* (`V###__same_name.sql`) if no environment succeeded — in shared environments prefer **never editing an applied migration**; if another env already applied the broken version, add a *new* forward migration `V(n+1)__fix_xxx.sql` instead.
   - **Data-dependent failure** (e.g. constraint violated by existing rows): write a new migration that cleans/repairs the data first, then applies the constraint.
   - **Checksum mismatch** after a file was edited in place while some environment had already applied it: run Flyway repair to realign checksums — in this repo that means running the repair against the target DB with the exact same classpath:
     ```bash
     java -cp target/classes:$(cat target/classpath.txt) org.flywaydb.core.Flyway repair
     ```
     or boot with the repair flag surfaced by your deploy tooling. `flyway repair` only updates `flyway_schema_history` (checksums/descriptions/types) — it never touches business tables.
   - **Out-of-order collision** (a lower version arrived late): with `out-of-order=false` the boot fails by design (the comment in application.properties: a lower-version migration is an accident that must surface). The fix is renumbering the new migration above the latest applied version — check `SELECT max(installed_rank) FROM flyway_schema_history WHERE success;` first.
4. **Never:** delete/UPDATE `flyway_schema_history` rows by hand; drop/recreate the DB as a "fix" in prod; force `success = true` on a failed row.
5. **After repair:** redeploy the app, confirm boot passes Flyway, and verify:
   ```sql
   SELECT count(*) FROM flyway_schema_history WHERE NOT success;   -- must be 0
   ```
   If data was touched during the incident window, follow docs/runbooks/backup-restore.md for verification/PITR options.

---

## 6. Escalation

- 0–15 min: on-call triages per this runbook; open an incident channel for anything customer-visible.
- 15–30 min without a working mitigation, or any **data-integrity signal** (journal-entry drift, `ledger_failures` growing, dead-lettered outbox events): page the secondary on-call and the owning engineers.
- Suspected data loss / restore needed: this is an incident lead decision — invoke docs/runbooks/backup-restore.md section 4.
