ALTER TABLE goods_receipts
    ADD COLUMN over_receipt_approved BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN over_receipt_reason TEXT,
    ADD COLUMN over_receipt_approved_by BIGINT;

ALTER TABLE goods_receipts
    ADD CONSTRAINT fk_goods_receipts_over_receipt_approved_by
        FOREIGN KEY (over_receipt_approved_by) REFERENCES users(id) ON DELETE RESTRICT;

ALTER TABLE goods_receipts
    ADD CONSTRAINT ck_goods_receipts_over_receipt_reason
        CHECK (over_receipt_approved = FALSE OR NULLIF(BTRIM(over_receipt_reason), '') IS NOT NULL);

CREATE INDEX idx_goods_receipts_over_receipt_approval
    ON goods_receipts(over_receipt_approved, over_receipt_approved_by);

INSERT INTO permissions (code, module, description) VALUES
    ('purchasing:over-receipt', 'PURCHASING', 'Approve receipt quantities above the purchase order')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN' AND p.code = 'purchasing:over-receipt'
ON CONFLICT (role_id, permission_id) DO NOTHING;
