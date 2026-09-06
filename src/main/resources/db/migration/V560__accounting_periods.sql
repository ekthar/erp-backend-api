-- V560: accounting periods — the org-scoped fiscal-calendar backbone for the ledger.
--
-- Each row is a posting window (a month like '2026-04' or a fiscal year like
-- 'FY2026-27') that the accounting module uses to control the single posting path
-- in JournalPostingEngine:
--
--   OPEN    — postings with entry_date inside the range are accepted (default).
--   CLOSED  — postings are rejected (AccountingExceptions.PeriodClosed -> 409).
--   LOCKED  — postings are rejected with a stronger message; locking is terminal
--             (reopen is refused) and is reached through close-year carry forward.
--
-- Locking is opt-in per organization: an entry date with NO covering period row is
-- posted normally, so orgs that never configure periods are unaffected.
--
-- Additive only: no existing rows or schema are modified.

CREATE TABLE accounting_periods (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    period_name VARCHAR(30) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    closed_by BIGINT,
    closed_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_accounting_periods_status CHECK (status IN ('OPEN', 'CLOSED', 'LOCKED')),
    CONSTRAINT chk_accounting_periods_range CHECK (end_date >= start_date),
    CONSTRAINT uq_accounting_periods_org_start UNIQUE (organization_id, start_date),
    CONSTRAINT fk_accounting_periods_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_accounting_periods_closed_by FOREIGN KEY (closed_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_accounting_periods_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_accounting_periods_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL
);

-- Hot lookup path for the posting guard (resolve the period containing an entry date).
CREATE INDEX idx_accounting_periods_org_start ON accounting_periods (organization_id, start_date);
