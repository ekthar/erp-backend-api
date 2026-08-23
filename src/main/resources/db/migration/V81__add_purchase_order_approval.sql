INSERT INTO permissions (code, module, description)
VALUES ('purchase-orders:approve', 'PURCHASING', 'Approve draft purchase orders')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code = 'purchase-orders:approve'
ON CONFLICT (role_id, permission_id) DO NOTHING;

ALTER TABLE purchase_orders
    ADD CONSTRAINT ck_purchase_orders_status
    CHECK (status IN ('DRAFT', 'APPROVED', 'CLOSED', 'CANCELLED'));
