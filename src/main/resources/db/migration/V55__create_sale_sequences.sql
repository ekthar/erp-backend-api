CREATE TABLE sale_sequences (
    organization_id BIGINT NOT NULL,
    store_id BIGINT NOT NULL,
    financial_year_start DATE NOT NULL,
    last_number BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT pk_sale_sequences PRIMARY KEY (organization_id, store_id, financial_year_start),
    CONSTRAINT chk_sale_sequences_last_number_positive CHECK (last_number >= 0),
    CONSTRAINT fk_sale_sequences_organization FOREIGN KEY (organization_id)
        REFERENCES organizations(id) ON DELETE RESTRICT,
    CONSTRAINT fk_sale_sequences_store FOREIGN KEY (store_id)
        REFERENCES stores(id) ON DELETE RESTRICT
);
