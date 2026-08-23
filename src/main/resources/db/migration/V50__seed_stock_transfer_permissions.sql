INSERT INTO permissions (code, module, description)
VALUES
    ('stock-transfers:access', 'STOCK_TRANSFERS', 'List stock transfers'),
    ('stock-transfers:create', 'STOCK_TRANSFERS', 'Create stock transfer drafts'),
    ('stock-transfers:read', 'STOCK_TRANSFERS', 'Read stock transfer details'),
    ('stock-transfers:update', 'STOCK_TRANSFERS', 'Update stock transfer drafts'),
    ('stock-transfers:ship', 'STOCK_TRANSFERS', 'Ship stock transfers'),
    ('stock-transfers:receive', 'STOCK_TRANSFERS', 'Receive stock transfers')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'STOCK_TRANSFERS'
ON CONFLICT (role_id, permission_id) DO NOTHING;
