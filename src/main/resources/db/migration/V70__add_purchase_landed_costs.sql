ALTER TABLE goods_receipts
    ADD COLUMN landed_cost_total DECIMAL(18,2) NOT NULL DEFAULT 0.00,
    ADD COLUMN landed_cost_tax_treatment VARCHAR(30) NOT NULL DEFAULT 'INVENTORY_COST';

ALTER TABLE goods_receipts
    ADD CONSTRAINT ck_goods_receipts_landed_cost_nonnegative CHECK (landed_cost_total >= 0),
    ADD CONSTRAINT ck_goods_receipts_landed_cost_tax_treatment CHECK (landed_cost_tax_treatment IN ('INVENTORY_COST'));
