-- =============================================================================
-- V518: Outbox dead-letter state and exponential backoff scheduling
-- =============================================================================
-- Adds the columns and index the hardened relay needs to reschedule transient
-- failures with an exponential capped backoff and to park exhausted events in a
-- distinct DEAD_LETTER state for inspection and manual re-drive.
--
-- All new columns are nullable. Existing PENDING rows keep next_attempt_at NULL,
-- which the claim query treats as immediately eligible, so no backfill is needed
-- and current rows stay valid.
-- =============================================================================

ALTER TABLE outbox_events ADD COLUMN IF NOT EXISTS next_attempt_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE outbox_events ADD COLUMN IF NOT EXISTS last_error TEXT;
ALTER TABLE outbox_events ADD COLUMN IF NOT EXISTS failed_at TIMESTAMP WITH TIME ZONE;

-- Supports the claim query, which selects PENDING and transient FAILED rows whose
-- backoff window has elapsed (next_attempt_at IS NULL OR next_attempt_at <= now).
CREATE INDEX IF NOT EXISTS idx_outbox_claimable
    ON outbox_events(status, next_attempt_at)
    WHERE status IN ('PENDING', 'FAILED');

-- Permission that guards the dead-letter administration endpoints.
INSERT INTO permissions (code, module, description)
VALUES ('outbox:manage', 'OUTBOX', 'Inspect and re-drive dead-lettered outbox events')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code = 'outbox:manage'
ON CONFLICT (role_id, permission_id) DO NOTHING;
