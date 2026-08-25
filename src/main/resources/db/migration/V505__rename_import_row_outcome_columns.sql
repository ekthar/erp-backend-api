-- Keep durable post-import reconciliation: retain the final row outcome and the
-- created product reference, and record why non-imported rows were skipped.
ALTER TABLE product_import_rows
    RENAME COLUMN final_status TO outcome_status;

ALTER TABLE product_import_rows
    ADD COLUMN outcome_code VARCHAR(80),
    ADD COLUMN outcome_at TIMESTAMPTZ,
    ADD CONSTRAINT chk_product_import_row_outcome_status
        CHECK (outcome_status IS NULL OR outcome_status IN ('IMPORTED', 'SKIPPED'));
