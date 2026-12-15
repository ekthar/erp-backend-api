-- V552: PDC (post-dated cheque) module schema.
--
-- pdc_cheques tracks post-dated cheques (received and issued) until their future
-- post_date, when they are cleared and posted to the ledger through the accounting
-- posting contract (LedgerPostingContract.postBalancedEntry). Cheque lifecycle:
-- PENDING -> CLEARED | NOT_CLEARED | BOUNCED; a bounced cheque may be resubmitted
-- as a NEW pending cheque linked through resubmission_of_id.
--
-- pdc_day_limits carries a per-day cap on total PAYMENT cheque amounts (each date
-- can carry its own limit; dates without a row are unlimited).
--
-- pdc_reminders is a reminder-marker table written by the daily PDC reminder job;
-- the composite PK makes repeats (same cheque, same day) impossible.
--
-- pdc_cheque_report is a convenience read model joining the owning bank/counter
-- account names (accounts) and the optional party display name (parties) so the
-- PDC module never needs a Java-side cross-module table reference.
--
-- Additive only: no existing rows or schema are modified.

CREATE TABLE pdc_cheques (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    direction VARCHAR(8) NOT NULL,
    cheque_no VARCHAR(40) NOT NULL,
    bank_account_id BIGINT NOT NULL,
    counter_ledger_account_id BIGINT NOT NULL,
    party_id BIGINT,
    amount NUMERIC(18,2) NOT NULL,
    cheque_date DATE NOT NULL,
    post_date DATE NOT NULL,
    status VARCHAR(16) NOT NULL DEFAULT 'PENDING',
    bill_no VARCHAR(40),
    resubmission_of_id BIGINT,
    cleared_at TIMESTAMPTZ,
    clear_narration VARCHAR(300),
    journal_entry_id BIGINT,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_pdc_cheques_direction CHECK (direction IN ('RECEIPT', 'PAYMENT')),
    CONSTRAINT chk_pdc_cheques_status CHECK (status IN ('PENDING', 'CLEARED', 'NOT_CLEARED', 'BOUNCED')),
    CONSTRAINT chk_pdc_cheques_amount CHECK (amount > 0),
    CONSTRAINT fk_pdc_cheques_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_pdc_cheques_bank_account FOREIGN KEY (bank_account_id) REFERENCES accounts (id),
    CONSTRAINT fk_pdc_cheques_counter_account FOREIGN KEY (counter_ledger_account_id) REFERENCES accounts (id),
    CONSTRAINT fk_pdc_cheques_party FOREIGN KEY (party_id) REFERENCES parties (id),
    CONSTRAINT fk_pdc_cheques_resubmission FOREIGN KEY (resubmission_of_id) REFERENCES pdc_cheques (id),
    CONSTRAINT fk_pdc_cheques_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_pdc_cheques_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL
);

-- Cheques can repeat (same number on different dates), so a covering index instead
-- of a unique constraint on (organization_id, cheque_no, post_date).
CREATE INDEX idx_pdc_cheques_org_post_date ON pdc_cheques (organization_id, post_date);
CREATE INDEX idx_pdc_cheques_org_status ON pdc_cheques (organization_id, status);
CREATE INDEX idx_pdc_cheques_bank ON pdc_cheques (bank_account_id);

CREATE TABLE pdc_day_limits (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    limit_date DATE NOT NULL,
    max_total NUMERIC(18,2) NOT NULL,
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_pdc_day_limits_max_total CHECK (max_total >= 0),
    CONSTRAINT uq_pdc_day_limits_org_date UNIQUE (organization_id, limit_date),
    CONSTRAINT fk_pdc_day_limits_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_pdc_day_limits_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_pdc_day_limits_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL
);

CREATE TABLE pdc_reminders (
    cheque_id BIGINT NOT NULL,
    reminder_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT pk_pdc_reminders PRIMARY KEY (cheque_id, reminder_date),
    CONSTRAINT fk_pdc_reminders_cheque FOREIGN KEY (cheque_id) REFERENCES pdc_cheques (id) ON DELETE CASCADE
);

-- Read model for the PDC report and voucher print: resolves account and party
-- display names so module Java code only reads pdc-owned tables.
CREATE OR REPLACE VIEW pdc_cheque_report AS
SELECT c.id,
       c.organization_id,
       c.direction,
       c.cheque_no,
       c.bank_account_id,
       ba.name   AS bank_account_name,
       c.counter_ledger_account_id,
       ca.name   AS counter_ledger_name,
       c.party_id,
       p.display_name AS party_name,
       c.amount,
       c.cheque_date,
       c.post_date,
       c.status,
       c.bill_no,
       c.resubmission_of_id,
       c.cleared_at,
       c.clear_narration,
       c.journal_entry_id,
       c.version,
       c.created_by,
       c.updated_by,
       c.created_at,
       c.updated_at
FROM pdc_cheques c
JOIN accounts ba ON ba.id = c.bank_account_id
JOIN accounts ca ON ca.id = c.counter_ledger_account_id
LEFT JOIN parties p ON p.id = c.party_id;
