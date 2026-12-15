-- EPIC-E: journal idempotency backstop.
-- The reusable JournalPostingEngine guards against double-posting the same source
-- document via a read-then-insert check on (organization_id, source_type, source_id).
-- For the event-driven path the engine was built to serve, two concurrent deliveries
-- of the same domain event can both miss that application-level guard before either
-- commits, so a real database constraint is required as the authoritative backstop.
--
-- The uniqueness is scoped to POSTED entries only: a DRAFT or REVERSED entry for the
-- same source must not block a genuine posting, and only one POSTED entry may exist
-- per source. entry_no already carries UNIQUE(organization_id, entry_no) incidentally,
-- but that is not a purpose-built guarantee, so this partial index makes the invariant
-- explicit and status-aware.
CREATE UNIQUE INDEX IF NOT EXISTS uidx_journal_entries_posted_source
    ON journal_entries (organization_id, source_type, source_id)
    WHERE status = 'POSTED' AND source_id IS NOT NULL;
