-- V562: Bank reconciliation module schema.
--
-- bank_statements holds an imported bank statement for one bank ledger account
-- (an accounts row owned by accounting). Lifecycle: OPEN -> RECONCILED.
--
-- bank_statement_lines are the individual statement movements. SIGN CONVENTION
-- (documented here and in the Java module): amount > 0 is money INTO the bank
-- (deposits, receipts, interest credits); amount < 0 is money OUT of the bank
-- (payments, charges, fees). In double entry an increase of the bank ASSET
-- account is a DEBIT, so:
--     amount > 0  <->  DEBIT line on the bank account journal line
--     amount < 0  <->  CREDIT line on the bank account journal line
-- This mirrors the existing posting code (a captured customer payment debits
-- cash; a PDC RECEIPT clearing debits the bank account).
--
-- Matching model:
--   UNMATCHED -> MATCHED (matched to an existing POSTED journal entry,
--                         match_type AUTO | MANUAL)
--             -> MATCHED (line posted from the module itself through the
--                         accounting LedgerPostingContract, match_type POSTED)
--             -> IGNORED (line excluded from reconciliation).
-- matched_journal_entry_id and posted_journal_entry_id deliberately carry NO
-- foreign key: journal_entries is accounting-owned and must not be coupled to
-- this module's schema.
--
-- bank_statement_report is a convenience read model resolving the owning bank
-- account display name (accounts) so the module's Java code never needs a
-- cross-module table reference for enrichment.
--
-- bank_recon_bank_journal_view is the module's single cross-module read
-- surface for auto/manual matching: journal lines joined to their posting
-- headers (accounting-owned tables read via this view only, SQL-side).
--
-- Additive only: no existing rows or schema are modified.

CREATE TABLE bank_statements (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    bank_account_id BIGINT NOT NULL,
    statement_ref VARCHAR(60) NOT NULL,
    from_date DATE,
    to_date DATE,
    imported_by BIGINT,
    imported_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    status VARCHAR(16) NOT NULL DEFAULT 'OPEN',
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_bank_statements_status CHECK (status IN ('OPEN', 'RECONCILED')),
    CONSTRAINT uq_bank_statements_org_ref UNIQUE (organization_id, statement_ref),
    CONSTRAINT fk_bank_statements_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_bank_statements_bank_account FOREIGN KEY (bank_account_id) REFERENCES accounts (id),
    CONSTRAINT fk_bank_statements_imported_by FOREIGN KEY (imported_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_bank_statements_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_bank_statements_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL
);

CREATE INDEX idx_bank_statements_org_status ON bank_statements (organization_id, status);
CREATE INDEX idx_bank_statements_bank_account ON bank_statements (bank_account_id);

CREATE TABLE bank_statement_lines (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    statement_id BIGINT NOT NULL,
    line_no INT NOT NULL,
    value_date DATE NOT NULL,
    description VARCHAR(300),
    reference_no VARCHAR(60),
    -- Sign convention: credit positive = money in, debit negative = money out.
    amount NUMERIC(18,2) NOT NULL,
    match_status VARCHAR(16) NOT NULL DEFAULT 'UNMATCHED',
    matched_journal_entry_id BIGINT,
    matched_at TIMESTAMPTZ,
    matched_by BIGINT,
    match_type VARCHAR(12),
    posted_journal_entry_id BIGINT,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_bank_statement_lines_amount CHECK (amount <> 0),
    CONSTRAINT chk_bank_statement_lines_match_status CHECK (match_status IN ('UNMATCHED', 'MATCHED', 'IGNORED')),
    -- POSTED covers lines posted from the module itself (charge/interest);
    -- AUTO/MANUAL cover lines matched to pre-existing posted journal entries.
    CONSTRAINT chk_bank_statement_lines_match_type CHECK (match_type IS NULL OR match_type IN ('AUTO', 'MANUAL', 'POSTED')),
    CONSTRAINT uq_bank_statement_lines_statement_line UNIQUE (statement_id, line_no),
    CONSTRAINT fk_bank_statement_lines_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_bank_statement_lines_statement FOREIGN KEY (statement_id) REFERENCES bank_statements (id) ON DELETE CASCADE,
    CONSTRAINT fk_bank_statement_lines_matched_by FOREIGN KEY (matched_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_bank_statement_lines_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_bank_statement_lines_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL
);

-- matched_journal_entry_id / posted_journal_entry_id intentionally have NO
-- foreign key: journal_entries is owned by the accounting module.

CREATE INDEX idx_bank_statement_lines_statement ON bank_statement_lines (statement_id);
CREATE INDEX idx_bank_statement_lines_org_match_status ON bank_statement_lines (organization_id, match_status);

-- Read model for header enrichment: resolves the owning bank account display
-- name so module Java code only reads bankrecon-owned tables.
CREATE OR REPLACE VIEW bank_statement_report AS
SELECT s.id,
       s.organization_id,
       s.bank_account_id,
       ba.name AS bank_account_name,
       s.statement_ref,
       s.from_date,
       s.to_date,
       s.imported_by,
       s.imported_at,
       s.status,
       s.version,
       s.created_by,
       s.updated_by,
       s.created_at,
       s.updated_at
FROM bank_statements s
JOIN accounts ba ON ba.id = s.bank_account_id;

-- Single cross-module read surface for matching: posted/unposted journal lines
-- joined to their headers. The bankrecon Java code reads accounting data ONLY
-- through this view (SQL-side reference, no accounting table in Java).
CREATE OR REPLACE VIEW bank_recon_bank_journal_view AS
SELECT je.id AS journal_entry_id,
       je.organization_id,
       je.entry_no,
       je.entry_date,
       je.status,
       je.source_type,
       je.source_id,
       jel.id AS journal_line_id,
       jel.account_id,
       jel.debit,
       jel.credit,
       jel.reference_no,
       jel.narration
FROM journal_entry_lines jel
JOIN journal_entries je ON je.id = jel.journal_entry_id;
