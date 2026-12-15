-- V564: GSTR-2B import + reconciliation schema.
--
-- gstr_2b_imports holds one portal payload per (organization, period month, year). The
-- unique constraint enforces "one import per period"; re-importing a period replaces the
-- previous rows (application deletes the old import; the FK cascades to the invoices).
--
-- gstr_2b_invoices holds the flattened invoice lines parsed from the GSTR-2B portal JSON
-- (sections b2b/b2ba/cdnr/cdnra). match_status is the reconciliation outcome against the
-- books-side purchase invoices:
--   MATCHED          - found in books on (supplier GSTIN + invoice number), tax within tolerance
--   POSSIBLE_MATCH   - no exact key, but a books invoice matches on number or GSTIN with
--                      total tax within the +/-1.00 tolerance
--   MISMATCH         - exact key found in books but tax amounts differ beyond tolerance
--   MISSING_IN_BOOKS - present in 2B with no plausible books counterpart
--   PENDING          - imported but not yet reconciled
--
-- Additive only: no existing tables are modified.

CREATE TABLE gstr_2b_imports (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    period_month INT NOT NULL,
    period_year INT NOT NULL,
    imported_by BIGINT,
    imported_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    invoice_count INT NOT NULL DEFAULT 0,
    total_taxable NUMERIC(18,2) NOT NULL DEFAULT 0.00,
    total_tax NUMERIC(18,2) NOT NULL DEFAULT 0.00,
    raw_payload JSONB,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_gstr_2b_imports_org_period UNIQUE (organization_id, period_month, period_year),
    CONSTRAINT ck_gstr_2b_imports_month CHECK (period_month BETWEEN 1 AND 12),
    CONSTRAINT ck_gstr_2b_imports_year CHECK (period_year BETWEEN 2000 AND 2100),
    CONSTRAINT ck_gstr_2b_imports_version_nonnegative CHECK (version >= 0),
    CONSTRAINT fk_gstr_2b_imports_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_gstr_2b_imports_imported_by FOREIGN KEY (imported_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_gstr_2b_imports_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_gstr_2b_imports_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL
);

CREATE TABLE gstr_2b_invoices (
    id BIGSERIAL PRIMARY KEY,
    import_id BIGINT NOT NULL,
    gstin VARCHAR(15) NOT NULL,
    invoice_no VARCHAR(100) NOT NULL,
    invoice_date DATE NOT NULL,
    taxable_value NUMERIC(18,2) NOT NULL DEFAULT 0.00,
    igst NUMERIC(18,2) NOT NULL DEFAULT 0.00,
    cgst NUMERIC(18,2) NOT NULL DEFAULT 0.00,
    sgst NUMERIC(18,2) NOT NULL DEFAULT 0.00,
    cess NUMERIC(18,2) NOT NULL DEFAULT 0.00,
    place_of_supply VARCHAR(10),
    doc_type VARCHAR(12) NOT NULL DEFAULT 'B2B',
    match_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    match_note VARCHAR(300),
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT fk_gstr_2b_invoices_import FOREIGN KEY (import_id)
        REFERENCES gstr_2b_imports (id) ON DELETE CASCADE,
    CONSTRAINT ck_gstr_2b_invoices_match_status CHECK (
        match_status IN ('PENDING', 'MATCHED', 'MISSING_IN_BOOKS', 'MISMATCH', 'POSSIBLE_MATCH')),
    CONSTRAINT ck_gstr_2b_invoices_doc_type CHECK (doc_type IN ('B2B', 'B2BA', 'CDNR', 'CDNRA')),
    CONSTRAINT ck_gstr_2b_invoices_version_nonnegative CHECK (version >= 0)
);

CREATE INDEX idx_gstr_2b_imports_org ON gstr_2b_imports (organization_id);
CREATE INDEX idx_gstr_2b_invoices_import ON gstr_2b_invoices (import_id);
CREATE INDEX idx_gstr_2b_invoices_import_status ON gstr_2b_invoices (import_id, match_status);
CREATE INDEX idx_gstr_2b_invoices_gstin ON gstr_2b_invoices (gstin);
