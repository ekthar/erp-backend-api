# Performance / Load Testing

Covers Jira **EPIC-17 / F-17.3 — Performance (API load tests)**.

## Tooling

[k6](https://k6.io/) scripts live in [`perf/k6/`](k6/). Install once:

```bash
# Windows (winget)
winget install k6 --source winget
# or: choco install k6   |   macOS: brew install k6
```

## What the script does

`erp-load-test.js` runs two concurrent scenarios against a live instance:

| Scenario | Traffic | SLO threshold |
|---|---|---|
| `browse` | authenticated `GET /api/v1/customers`, `GET /api/v1/products` (paged) | p95 < 500 ms |
| `writers` | authenticated `POST /api/v1/customers` (creates real rows) | p95 < 800 ms |

Global gates: error rate < 1%, check pass rate > 99%. Default profile ramps to
**50 read VUs / 5 write VUs** over ~8 minutes; `-e SMOKE=true` runs a ~90 s sanity pass.

## Running

1. Boot the backend with Postgres + Redis reachable (locally: `docker-compose.yml`
   services + `./mvnw spring-boot:run -Dspring-boot.run.profiles=dev`).
2. Run:

```bash
k6 run -e BASE_URL=http://localhost:8080 \
       -e IDENTIFIER=superadmin \
       -e PASSWORD='<password>' \
       perf/k6/erp-load-test.js
```

The load user needs the `customers:read` and `customers:create` permissions
(the seeded SUPERADMIN has all permissions). Login-abuse protection is backed by
Redis, so repeated failed logins during profiling will lock the identifier out —
use valid credentials.

## Interpreting results

k6 prints `thresholds=...` at the end: `✓` means the SLO held. The custom metrics
`erp_read_latency_ms` / `erp_write_latency_ms` give per-class trends. If p95 blows
past the thresholds while CPU is low, check connection-pool saturation
(`spring.datasource.hikari` logging) and Redis round-trips before adding hardware.

## Notes

- Write traffic inserts real rows — run against a disposable database, not production.
- Scenario sizes and thresholds are intentionally conservative baselines; tune them
  per environment as real hardware profiles emerge.
- 4 integration tests and this load profile need Docker/Testcontainers locally;
  CI (`.github/workflows/backend-ci.yml`) runs the full suite with a Postgres service.
