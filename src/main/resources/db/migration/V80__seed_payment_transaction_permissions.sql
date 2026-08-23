INSERT INTO permissions (code, description, module) VALUES
    ('payment_transactions:create', 'Record gateway attempts or webhook updates', 'PAYMENTS'),
    ('payment_transactions:read',   'View payment transaction logs and history', 'PAYMENTS')
    ON CONFLICT (code) DO NOTHING;


INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'PAYMENTS'
    ON CONFLICT (role_id, permission_id) DO NOTHING;