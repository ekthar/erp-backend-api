INSERT INTO permissions (code, description, module) VALUES
('payment_methods:create', 'Create new payment method records', 'PAYMENT_METHODS'),
('payment_methods:read',   'View payment method details and lists', 'PAYMENT_METHODS'),
('payment_methods:update', 'Update payment method configuration and status', 'PAYMENT_METHODS'),
('payment_methods:delete', 'Delete payment method records', 'PAYMENT_METHODS')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
AND p.module = 'PAYMENT_METHODS'
ON CONFLICT (role_id, permission_id) DO NOTHING;