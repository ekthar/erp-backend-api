-- =============================================================================
-- V90: Claim columns for concurrent outbox relay workers
-- =============================================================================
-- A relay worker claims rows as PROCESSING before publishing. Stale claims are
-- returned to PENDING after the configured claim timeout so a crashed worker
-- cannot strand an event permanently.
-- =============================================================================

ALTER TABLE outbox_events ADD COLUMN IF NOT EXISTS claimed_at TIMESTAMP WITH TIME ZONE;
CREATE INDEX IF NOT EXISTS idx_outbox_processing_claimed_at
    ON outbox_events(status, claimed_at)
    WHERE status = 'PROCESSING';
