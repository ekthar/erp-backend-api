INSERT INTO permissions (code, module, description)
VALUES
    ('stock-adjustments:access', 'STOCK_ADJUSTMENTS', 'List stock adjustments'),
    ('stock-adjustments:create', 'STOCK_ADJUSTMENTS', 'Create stock adjustment drafts'),
    ('stock-adjustments:read', 'STOCK_ADJUSTMENTS', 'Read stock adjustment details'),
    ('stock-adjustments:update', 'STOCK_ADJUSTMENTS', 'Update stock adjustment drafts'),
    ('stock-adjustments:approve', 'STOCK_ADJUSTMENTS', 'Approve stock adjustments')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'STOCK_ADJUSTMENTS'
ON CONFLICT (role_id, permission_id) DO NOTHING;
