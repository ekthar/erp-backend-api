ALTER TABLE payments
    ADD COLUMN IF NOT EXISTS organization_id BIGINT;

UPDATE payments p
SET organization_id = s.organization_id
FROM sales s
WHERE p.sale_id = s.id
  AND p.organization_id IS NULL;

ALTER TABLE payments
    ALTER COLUMN organization_id SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_payments_org_sale ON payments(organization_id, sale_id);

ALTER TABLE refunds
    ADD COLUMN IF NOT EXISTS organization_id BIGINT,
    ADD COLUMN IF NOT EXISTS payment_method_id BIGINT;

UPDATE refunds r
SET organization_id = s.organization_id
FROM sales s
WHERE r.sale_id = s.id
  AND r.organization_id IS NULL;

ALTER TABLE refunds
    ALTER COLUMN organization_id SET NOT NULL;

CREATE INDEX IF NOT EXISTS idx_refunds_org_sale ON refunds(organization_id, sale_id);

ALTER TABLE sale_returns
    ADD COLUMN IF NOT EXISTS organization_id BIGINT,
    ADD COLUMN IF NOT EXISTS idempotency_key VARCHAR(100),
    ADD COLUMN IF NOT EXISTS refund_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00;

UPDATE sale_returns sr
SET organization_id = s.organization_id
FROM sales s
WHERE sr.sale_id = s.id
  AND sr.organization_id IS NULL;

ALTER TABLE sale_returns
    ALTER COLUMN organization_id SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uk_sale_returns_org_idempotency
    ON sale_returns(organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_sale_returns_org_sale ON sale_returns(organization_id, sale_id);

ALTER TABLE sale_return_lines
    ADD COLUMN IF NOT EXISTS product_unit_id BIGINT;

UPDATE sale_return_lines rl
SET product_unit_id = sl.product_unit_id
FROM sale_lines sl
WHERE rl.original_sale_line_id = sl.id
  AND rl.product_unit_id IS NULL;

ALTER TABLE sale_return_lines
    ALTER COLUMN product_unit_id SET NOT NULL;

ALTER TABLE sale_return_lines
    ADD CONSTRAINT ck_sale_return_lines_quantity_positive CHECK (quantity > 0);
ALTER TABLE sale_return_lines
    ADD CONSTRAINT ck_sale_return_lines_refund_nonnegative CHECK (refund_amount >= 0);
