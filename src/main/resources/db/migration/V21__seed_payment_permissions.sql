INSERT INTO permissions (code, description, module) VALUES
('payments:create', 'Create and record new payment transactions', 'PAYMENTS'),
('payments:read',   'View payment transaction details and history', 'PAYMENTS'),
('payments:update', 'Update payment transaction details and status', 'PAYMENTS'),
('payments:delete', 'Void or delete payment records', 'PAYMENTS')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
AND p.module = 'PAYMENTS'
ON CONFLICT (role_id, permission_id) DO NOTHING;