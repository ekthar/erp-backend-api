# Backup & Restore Runbook — PostgreSQL 16 (erp-backend)

Applies to the `my_erp_app` database. Dev runs via `docker-compose.yml` (service `postgres`, container `erp-postgres`, image `postgres:16-alpine`, named volume `pgdata`). Prod should run PostgreSQL 16 with the same major version so `pg_dump`/`pg_restore` output is compatible in both directions.

The database is the system of record for multi-tenant accounting data (`journal_entries`, `journal_entry_lines`, `ledger_failures`) plus the transactional outbox (`outbox_events`). Losing it is unrecoverable; treat the backup pipeline as production-critical.

---

## 1. Strategy overview

| Layer | Tool | Cadence | Purpose |
|---|---|---|---|
| Logical full backup | `pg_dump` (custom format) | Nightly 01:30 local | Fast restore of whole DB, cross-version safe |
| WAL archiving | `wal-g` (preferred) or `pgBackRest` | Continuous (16 MB segments) | PITR to any second |
| Weekly base backup | `wal-g backup-push` / `pgBackRest backup` | Sundays 02:00 | Base for WAL replay |

RPO/RTO targets:

| Scenario | RPO target | RTO target |
|---|---|---|
| Accidental data change, noticed within the day | ~0 (PITR to just before the change) | 1–2 h (restore drill-proven) |
| Full cluster loss (volume/disk) | ≤ 5 min (last archived WAL segment) | 2–4 h (restore base + replay WAL) |
| Logical corruption (bad deploy wrote wrong data) | PITR to timestamp before deploy | 2–4 h |
| Single table dropped | PITR to timestamp into scratch DB, extract table | 1–2 h |

Retention: nightly dumps kept 30 days, weekly base backups + WAL kept 30 days, then archived monthly dumps for 1 year. Confirm with legal/finance before shortening — accounting data retention is a compliance requirement, not an ops preference.

---

## 2. Nightly `pg_dump` (both dev and prod)

Custom format (`-Fc`) is compressed, restorable in parallel with `pg_restore -j`, and can restore single tables.

```bash
# Nightly job (cron / k8s CronJob / systemd timer), run as the postgres OS user
PGHOST=localhost PGPORT=5432 PGDATABASE=my_erp_app
STAMP=$(date +%Y%m%d_%H%M%S)

pg_dump \
  --format=custom \
  --compress=9 \
  --no-owner \
  --no-privileges \
  --file=/backups/my_erp_app_${STAMP}.dump

# Integrity check: a dump that can't be listed is not a backup
pg_restore --list /backups/my_erp_app_${STAMP}.dump > /backups/my_erp_app_${STAMP}.toc || {
  echo "CORRUPT DUMP ${STAMP}" | mail -s "erp backup FAILED" oncall@…
  exit 1
}

# Push off-host immediately (the backup lives on different storage than the DB)
rclone copy /backups/my_erp_app_${STAMP}.dump remote:erp-backups/daily/ && \
  rclone check --one-way /backups remote:erp-backups/daily/

# Prune locals older than 7 days (off-host copies follow the 30-day policy)
find /backups -name 'my_erp_app_*.dump' -mtime +7 -delete
```

Verify the alerting on this job: no fresh dump file at 02:30 = pager alert. A backup pipeline that fails silently is worse than no backup.

Docker-compose dev equivalent (one-off):

```bash
docker exec erp-postgres pg_dump -U postgres --format=custom --no-owner \
  my_erp_app > ./backups/my_erp_app_dev_$(date +%Y%m%d_%H%M%S).dump
```

---

## 3. WAL archiving / PITR

Pick one tool and standardize. Both below are concrete; wal-g is the lighter default for this stack.

### Option A — wal-g (recommended)

1. Create the archive user and stanza config on the DB host:

```bash
# /var/lib/postgresql/.walg.json (owned by postgres, chmod 600)
{
  "WALG_S3_PREFIX": "s3://erp-db-backups/prod/walg",
  "AWS_ACCESS_KEY_ID": "<key>",
  "AWS_SECRET_ACCESS_KEY": "<secret>",
  "PGDATA": "/var/lib/postgresql/16/main",
  "PGHOST": "/var/run/postgresql"
}
```

2. Enable archiving in `postgresql.conf` (requires restart) and restart:

```ini
archive_mode = on
archive_command = '/usr/local/bin/wal-g wal-push %p'
archive_timeout = 60        # force a segment switch every 60s → bounds RPO to ~1–5 min
wal_level = replica
max_wal_senders = 3
```

3. Take the first base backup:

```bash
sudo -u postgres wal-g backup-push /var/lib/postgresql/16/main
```

4. Weekly Sunday 02:00 job: `wal-g backup-push ... && wal-g delete retain FULL 4 --confirm`

### Option B — pgBackRest

```ini
# /etc/pgbackrest/pgbackrest.conf
[global]
repo1-path=/backup/erp
repo1-retention-full=4
repo1-cipher-type=aes-256-cbc
process-max=4
start-fast=y

[my_erp_app]
pg1-path=/var/lib/postgresql/16/main
```

```bash
sudo -u postgres pgbackrest --stanza=my_erp_app stanza-create
sudo -u postgres pgbackrest --stanza=my_erp_app --type=full backup   # now, then weekly
```

`postgresql.conf`:

```ini
archive_mode = on
archive_command = 'pgbackrest --stanza=my_erp_app archive-push %p'
archive_timeout = 60
```

### Verify archiving is actually flowing

```bash
sudo -u postgres psql -c "SELECT archived_count, last_archived_wal, last_archived_time, failed_count FROM pg_stat_archiver;"
# last_archived_time older than ~5 min during business hours = investigate NOW
sudo -u postgres psql -c "SELECT pg_switch_wal();"   # force a segment to test the pipeline
```

---

## 4. Restore-to-timestamp drill (PITR) — full walkthrough

Do this in a sandbox host/namespace, never pointing at prod data files. Target example: `2026-09-06 11:42:00 IST` = `2026-09-06 06:12:00 UTC`.

### Step 0 — Scope and safety

- Identify the incident timestamp from app logs (traceId in log lines when OTLP tracing export is enabled) or `ledger_failures.occurred_at` / `outbox_events.created_at`.
- Confirm the base backup predates the target timestamp (`wal-g backup-list` / `pgbackrest info`).
- Notify on-call and freeze the app deploy train for the drill window.

### Step 1 — Stop the app

Prevent new writes against the cluster being restored:

```bash
kubectl scale deployment erp-backend --replicas=0
# or: systemctl stop erp-backend
```

### Step 2 — Restore the base backup into a fresh PGDATA

```bash
# wal-g
sudo -u postgres env $(cat /var/lib/postgresql/.walg.json | xargs) \
  wal-g backup-fetch /var/lib/postgresql/16/restore PGDATA_LATEST
# or pin a backup: wal-g backup-fetch ... <backup-name>

# pgBackRest equivalent
sudo -u postgres pgbackrest --stanza=my_erp_app \
  --set=<backup-set> --delta restore
```

### Step 3 — Configure recovery to the timestamp

```bash
# PG16: touch the recovery signal file
sudo -u postgres touch /var/lib/postgresql/16/restore/recovery.signal

cat >> /var/lib/postgresql/16/restore/postgresql.auto.conf <<'EOF'
restore_command = '/usr/local/bin/wal-g wal-fetch "%f" "%p"'
recovery_target_time = '2026-09-06 06:12:00+00'
recovery_target_action = 'pause'      # pause at target so we can verify before promoting
recovery_target_inclusive = true
EOF
```

(pgBackRest: `restore_command = 'pgbackrest --stanza=my_erp_app archive-get "%f" "%p"'`.)

### Step 4 — Start the cluster and let WAL replay

```bash
sudo -u postgres pg_ctl -D /var/lib/postgresql/16/restore start
# Watch replay:
sudo -u postgres psql -c "SELECT pg_is_in_recovery();"
tail -f /var/log/postgresql/restore.log   # "recovery stopping before/at commit ..."
```

### Step 5 — Verify BEFORE promoting

```bash
# 5a. Migration history is consistent and complete
sudo -u postgres psql -d my_erp_app \
  -c "SELECT installed_rank, version, description, success FROM flyway_schema_history ORDER BY installed_rank DESC LIMIT 10;"
-- every row must have success = true; the latest version must match the app's
-- highest V*.sql migration (the drill runs against the app version you plan to run).

# 5b. Accounting spot checks: journal entries balance per entry
sudo -u postgres psql -d my_erp_app -c "
SELECT je.id, je.entry_no, je.status,
       sum(jel.debit)  AS total_debit,
       sum(jel.credit) AS total_credit,
       sum(jel.debit) - sum(jel.credit) AS drift
FROM journal_entries je
JOIN journal_entry_lines jel ON jel.journal_entry_id = je.id
WHERE je.entry_date >= date_trunc('month', now() - interval '1 month')
GROUP BY je.id, je.entry_no, je.status
HAVING sum(jel.debit) <> sum(jel.credit)
LIMIT 20;"
-- must return 0 rows. Drift rows = restore to an inconsistent instant; move
-- recovery_target_time earlier/later and re-run Steps 3–5.

# 5c. Row counts around the incident timestamp
sudo -u postgres psql -d my_erp_app -c "
SELECT count(*) FROM outbox_events WHERE status <> 'PUBLISHED';"

# 5d. Row counts in the affected table vs prod (read-only compare)
```

### Step 6 — Promote and bring the app back

```bash
sudo -u postgres psql -c "SELECT pg_wal_replay_resume();"
sudo -u postgres psql -c "SELECT pg_promote();"       # ends recovery — clock starts ticking, no more PITR
```

Then start the app **in maintenance / read-only mode first** if your deploy tooling supports it, smoke test login and one sale flow, and only then scale up:

```bash
kubectl scale deployment erp-backend --replicas=<n>
```

### Step 7 — Post-restore

- If restoring over a live prod cluster: after promote, take an **immediate new base backup** (`wal-g backup-push`) — the archive history up to the old base is now superseded.
- Write down actual wall-clock time per step; feed the RTO table above.

---

## 5. Logical restore from a nightly dump (non-PITR path)

```bash
createdb -h localhost -U postgres my_erp_app_restored
pg_restore -h localhost -U postgres -d my_erp_app_restored \
  --jobs=4 --no-owner --no-privileges \
  /backups/my_erp_app_20260906_013000.dump
```

Single-table extraction (e.g. recovering one dropped table):

```bash
pg_restore --list /backups/my_erp_app_*.dump > restore.toc
# edit restore.toc, keep only the wanted TABLE + its indexes/constraints
pg_restore -h localhost -U postgres -d my_erp_app_restored --use-list=restore.toc \
  /backups/my_erp_app_20260906_013000.dump
```

Flyway note: the restored DB carries `flyway_schema_history`; the app validates schema on boot (`spring.jpa.hibernate.ddl-auto=validate`, `spring.flyway.enabled=true`), so never hand-edit either side to "make it fit."

---

## 6. Monthly backup verification checklist

Run against the **off-host copy**, not the local file. Record the result (date, dump id, drill outcome) in the ops log.

- [ ] Latest nightly dump exists off-host and is < 26 h old.
- [ ] `pg_restore --list <dump>` exits 0 and lists expected table count (~ all V* migrations applied).
- [ ] Test-restore the latest dump into a scratch database; boot the app against it (`DATABASE_URL` pointed at scratch) — startup must pass Flyway + Hibernate validate.
- [ ] `pg_stat_archiver.last_archived_time` within the last 5 minutes (or last business window for prod).
- [ ] WAL archive has continuous segments with no gaps since the last base backup (`wal-g wal-verify integrity` / `pgbackrest check`).
- [ ] Full PITR drill (Section 4) at least **quarterly**, monthly on staging; 0 drift rows in the journal-entry balance check.
- [ ] Restore jobs' alerts were tested once this month (kill the backup job, confirm the pager fires, re-enable).
- [ ] Off-host copy retention/pruning still matches policy (30 d / 1 y).
- [ ] Credentials for backup storage still valid (expiry check), restore host still able to fetch them.
