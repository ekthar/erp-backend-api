# On-call Checklist — erp-backend

Shift-start routine, first-response order of checks, and lookup recipes. Detailed incident handling lives in [incident-runbook.md](incident-runbook.md); backup/restore in [backup-restore.md](backup-restore.md).

---

## 1. First checks (start of shift / after every alert)

Order matters — start at the top, stop when you find the fire:

1. **Alerts firing** — match the alert name to the playbook:
   | Alert | Playbook |
   |---|---|
   | `ErpBackend5xxRateHigh` | incident-runbook.md §1 (5xx spike) |
   | `ErpBackendP99LatencyHigh` | §1 then §2 (latency is usually pool or query) |
   | `ErpBackendHikariPendingConnections` | §2 (DB pool exhaustion) |
   | `ErpBackend429Spike` | §3 / abuse check |
   | `ErpBackendJvmHeapHigh` | §1 step 3, GC panel first |
2. **Grafana dashboard** "ERP Backend (Spring Boot / Micrometer)" — in this order:
   - *HTTP request rate by uri and status* → is the error/duration isolated to one route?
   - *HikariCP connections* + *pool utilization* → DB pressure (pool cap 20 by default, `DB_POOL_MAX`)
   - *JVM heap* + *GC pause* + *thread count* → runtime health
   - *429 rate-limited requests* → abuse or retry storm (limiter fails open if Redis is down — a 429 flatline plus abuse reports means Redis is dead, not that traffic stopped)
   - *Outbox relay backlog* / *ledger failures* panels → if empty/"No data", the metrics aren't registered yet (documented in the panel descriptions) — fall back to the SQL probes in incident-runbook.md §4.
3. **Canary the app itself** — a pod can be "up" while broken:
   ```bash
   curl -s https://<prod-host>/actuator/health   # prod shows no details (application-prod.properties: show-details=never) — expect {"status":"UP"}
   curl -s https://<prod-host>/actuator/prometheus | head -5   # scrape path alive
   ```
4. **DB and Redis reachability** (dev compose: `docker ps` shows `erp-postgres` (postgres:16-alpine) and `erp-redis` (redis:7-alpine)):
   ```bash
   docker exec erp-postgres pg_isready
   docker exec erp-redis redis-cli ping
   ```
5. **Last deploys** — most incidents start with one. Check rollout history before deep-diving.

## 2. Dashboards and where they live

- **Primary dashboard:** `grafana/erp-backend-dashboard.json` — import into Grafana; select the Prometheus datasource that scrapes `/actuator/prometheus` (endpoints exposed: health, info, metrics, prometheus — see `management.endpoints.web.exposure.include` in application.properties).
- **Alert rules:** `grafana/alerting-rules.yaml` (Prometheus rule format — load via `rule_files` or a Grafana-managed ruler).
- Health endpoint in prod deliberately hides component details to unauthenticated callers; use the dashboard or an authorized health call for component state.

## 3. Escalation

- **0–15 min:** triage per §1 and incident-runbook.md. Open an incident channel for anything customer-visible.
- **15–30 min without mitigation:** page secondary on-call + owning engineers (outbox/accounting issues → accounting/ledger owners; auth/lockout → security owners).
- **Any data-integrity signal** (journal-entry drift, `ledger_failures` growth, `DEAD_LETTER` outbox rows, restore needed): escalate immediately as an incident-lead decision; start incident-runbook.md §5/§6 and do NOT attempt manual DB fixes.
- Rollbacks and pool-size changes are on-call-authorized; restore-to-timestamp is not.

## 4. Finding the org/tenant behind a complaint

All tenant data is keyed by `organization_id` (multi-tenant schema, not per-tenant DBs).

**By user id:**

```sql
-- 4a. The user and their organization
SELECT u.id AS user_id, u.username, u.display_name, u.is_active,
       u.organization_id, o.name AS organization_name
FROM users u
JOIN organizations o ON o.id = u.organization_id
WHERE u.id = <USER_ID>;
```

**By username (complaints usually arrive as "my login is …"):**

```sql
SELECT u.id, u.username, u.is_active, u.organization_id, o.name
FROM users u JOIN organizations o ON o.id = u.organization_id
WHERE u.username = '<username>';
```

Then scope the complaint to the tenant:

```sql
-- 4b. Their recent API-relevant state
SELECT count(*) FROM outbox_events
WHERE organization_id = <ORG_ID> AND status <> 'PUBLISHED';          -- stuck events?

SELECT count(*), max(occurred_at) FROM ledger_failures
WHERE organization_id = <ORG_ID>;                                     -- posting failures?

-- 4c. Recent journal activity (accounting complaints)
SELECT id, entry_no, entry_date, source_type, status, created_at
FROM journal_entries
WHERE organization_id = <ORG_ID>
ORDER BY created_at DESC LIMIT 20;
```

**Login complaint?** Lockouts are enforced via Redis counters after `security.login.max-attempts=5` failures within `security.login.attempt-window-seconds=900` (15 min), locking for `security.login.lock-seconds=900`. To check whether a user is currently locked, look for the login-attempt/lock Redis keys for their identifier:

```bash
docker exec erp-redis redis-cli keys '*login*'        # inspect key pattern, then TTL:
docker exec erp-redis redis-cli ttl '<key>'
```

Unlocking before the TTL expires is an incident-driven action — if you clear a lock, note it in the incident channel with the reason. Note the identifier may be the username, not the user id.

**Trace-level debugging:** when OTLP export is enabled (`OTLP_TRACING_ENABLED=true`, endpoint `OTEL_EXPORTER_OTLP_ENDPOINT`), app log lines carry `[erp-backend,<traceId>,<spanId>]`; ask the user/frontend for the approximate time + endpoint, grep the logs, and follow the traceId across replicas. Sampling is 10% (`TRACING_SAMPLING_PROBABILITY`) — a missing trace is normal, not a bug.
