INSERT INTO permissions (code, module, description)
VALUES
    ('products:import', 'PRODUCTS', 'Preview and import products from Excel workbooks'),
    ('products:export', 'PRODUCTS', 'Export products to Excel workbooks'),
    ('purchase-orders:export', 'PURCHASING', 'Export purchase orders to Excel workbooks')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id,2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('products:import', 'products:export', 'purchase-orders:export')
ON CONFLICT (role_id, permission_id) DO NOTHING;
