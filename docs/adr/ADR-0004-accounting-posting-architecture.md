# ADR-0004: Accounting posting architecture

- **Status:** Accepted
- **Date:** 2026-09

## Context

Every business flow that should hit the books — sale completion, purchase receipt, payment
capture/refund, inventory adjustment, return — needs balanced journal entries. Before EPIC-E
the posting logic risked being re-implemented per flow (sale posting in the sale module,
purchase posting in purchasing), with three recurring failure modes:

- unbalanced or double-posted entries when an event is redelivered or a caller retries;
- silent data loss when posting fails after the business transaction committed;
- account resolution rules duplicated per flow.

## Decision

**`JournalPostingEngine` is the single posting path.** One `@Service`
(`accounting/application/service/JournalPostingEngine`, also implementing
`LedgerPostingContract`) owns the whole posting invariant, and nothing else writes journal
entries:

1. each line is debit-XOR-credit;
2. every account is active and organization-owned;
3. `totalDebit == totalCredit`, greater than zero, with at least two lines;
4. idempotency on `(organizationId, sourceType, sourceId)` — a re-post of the same source
   returns the existing `POSTED` entry as-is;
5. header + lines are persisted as a `POSTED` entry with a deterministic `entryNo`.

**Posting rules drive account resolution.** Flows resolve their accounts from
organization-owned `posting_rules` via `PostingRuleResolver` (and `sales_ledger_mappings` /
`purchase_ledger_mappings` for sub-ledger mapping via `SubLedgerCalculator`). An
organization that has not configured rules for a flow simply no-ops — posting is opt-in per
org, mirroring the sale-ledger mapping-miss behaviour.

**Durability at the database level.** The application-level read-then-insert idempotency
check cannot protect against two concurrent deliveries of the same event (both miss, both
insert). `V520__accounting_journal_source_idempotency.sql` adds the authoritative backstop:

```sql
CREATE UNIQUE INDEX uidx_journal_entries_posted_source
    ON journal_entries (organization_id, source_type, source_id)
    WHERE status = 'POSTED' AND source_id IS NOT NULL;
```

The partial index is deliberate: only one POSTED entry may exist per source, while DRAFT or
REVERSED entries for the same source remain legal.

**`ledger_failures` is the durable worklist.** Event-driven posting runs in
`EventLedgerPostingService` behind AFTER_COMMIT listeners; because the publishing
transaction has already committed, posting runs in its own `REQUIRES_NEW` transaction. If
posting throws (or the partial index rejects a race), the failure is recorded as a
`ledger_failures` row (`V536__accounting_ledger_failures.sql`, indexed by
`(organization_id, aggregate_type, aggregate_id)` and `occurred_at`) in its own transaction,
giving reconciliation a durable, queryable worklist instead of relying on log scraping.
The business outcome is never rolled back by a posting failure.

**Event delivery is AFTER_COMMIT with an outbox backstop.** Domain listeners
(`SaleCompletedAccountingListener`, `PurchaseReceivedAccountingListener`,
`PaymentCaptured/RefundedAccountingListener`, `InventoryAdjustedAccountingListener`,
`CustomerUpdated/ProductUpdatedAccountingListener`) post on
`@TransactionalEventListener(AFTER_COMMIT)` for low-latency posting, while the transactional
outbox (ADR-0005) guarantees the event survives a crash between commit and listener
execution.

## Consequences

- **Positive:** one place to audit the posting invariant; redelivered/retried events can
  never double-post (partial unique index makes it impossible, not unlikely); posting
  failures are observable and re-drivable per aggregate.
- **Negative:** AFTER_COMMIT + REQUIRES_NEW means posting is not in the business
  transaction — a crash window exists between commit and posting, which is exactly what the
  outbox backstop and `ledger_failures` reconcile; two storage mechanisms (index +
  failure table) must both be understood.
- **Neutral:** flows that must write to accounting tables before the extraction completes
  (the `sale.*_write` table allowlist entries, ADR-0002) are transitional debt owned by
  EPIC-A; new flows must go through the engine, not the allowlist.
