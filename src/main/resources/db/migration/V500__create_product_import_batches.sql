CREATE TABLE product_import_batches (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id),
    created_by BIGINT,
    original_filename VARCHAR(255) NOT NULL,
    file_sha256 CHAR(64) NOT NULL,
    commit_token CHAR(36) NOT NULL,
    status VARCHAR(30) NOT NULL,
    preview_json TEXT NOT NULL,
    total_rows INTEGER NOT NULL CHECK (total_rows >= 0),
    importable_rows INTEGER NOT NULL CHECK (importable_rows >= 0),
    warning_rows INTEGER NOT NULL CHECK (warning_rows >= 0),
    rejected_rows INTEGER NOT NULL CHECK (rejected_rows >= 0),
    committed_rows INTEGER NOT NULL DEFAULT 0 CHECK (committed_rows >= 0),
    skipped_rows INTEGER NOT NULL DEFAULT 0 CHECK (skipped_rows >= 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    completed_at TIMESTAMPTZ,
    CONSTRAINT chk_product_import_batch_status
        CHECK (status IN ('PREVIEWED', 'COMMITTED', 'COMMIT_FAILED', 'REJECTED'))
);

CREATE INDEX idx_product_import_batches_org_created
    ON product_import_batches (organization_id, created_at DESC);

CREATE INDEX idx_product_import_batches_org_hash
    ON product_import_batches (organization_id, file_sha256);

CREATE UNIQUE INDEX uk_product_import_batches_commit_token
    ON product_import_batches (commit_token);
