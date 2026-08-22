INSERT INTO permissions (code, description, module) VALUES
('refunds:create', 'Create and issue new payment refunds', 'PAYMENTS'),
('refunds:read',   'View refund details and transaction history', 'PAYMENTS'),
('refunds:update', 'Update refund records or status', 'PAYMENTS'),
('refunds:delete', 'Void or delete refund entries', 'PAYMENTS')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
AND p.module = 'PAYMENTS'
ON CONFLICT (role_id, permission_id) DO NOTHING;