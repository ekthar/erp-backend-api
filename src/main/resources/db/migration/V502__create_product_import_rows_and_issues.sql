CREATE TABLE product_import_rows (
    id BIGSERIAL PRIMARY KEY,
    import_batch_id BIGINT NOT NULL REFERENCES product_import_batches(id) ON DELETE CASCADE,
    row_number INTEGER NOT NULL CHECK (row_number > 0),
    status VARCHAR(40) NOT NULL,
    sku VARCHAR(50),
    name VARCHAR(200),
    description VARCHAR(5000),
    product_type VARCHAR(30),
    track_batch BOOLEAN NOT NULL DEFAULT FALSE,
    track_serial BOOLEAN NOT NULL DEFAULT FALSE,
    track_expiry BOOLEAN NOT NULL DEFAULT FALSE,
    manual_barcode VARCHAR(100),
    created_product_id BIGINT,
    final_status VARCHAR(40),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_product_import_rows_batch_row UNIQUE (import_batch_id, row_number),
    CONSTRAINT chk_product_import_row_status CHECK (status IN ('IMPORTABLE', 'IMPORTABLE_WITH_WARNING', 'REJECTED'))
);

CREATE TABLE product_import_issues (
    id BIGSERIAL PRIMARY KEY,
    import_row_id BIGINT NOT NULL REFERENCES product_import_rows(id) ON DELETE CASCADE,
    severity VARCHAR(10) NOT NULL,
    column_name VARCHAR(100),
    code VARCHAR(80) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_product_import_issue_severity CHECK (severity IN ('ERROR', 'WARNING'))
);

CREATE INDEX idx_product_import_rows_batch_status
    ON product_import_rows (import_batch_id, status);

CREATE INDEX idx_product_import_issues_row
    ON product_import_issues (import_row_id);
