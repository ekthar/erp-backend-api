ALTER TABLE sales
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE sales
    ADD CONSTRAINT chk_sales_version_non_negative
        CHECK (version >= 0);

ALTER TABLE sales
    ADD CONSTRAINT chk_sales_totals_non_negative
        CHECK (subtotal >= 0
            AND discount_amount >= 0
            AND tax_amount >= 0
            AND grand_total >= 0);

CREATE INDEX idx_sales_history_org_date
    ON sales (organization_id, business_date, id DESC);

CREATE INDEX idx_sales_history_org_status
    ON sales (organization_id, status, id DESC);
