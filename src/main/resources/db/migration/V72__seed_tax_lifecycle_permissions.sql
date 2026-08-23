INSERT INTO permissions (code, module, description) VALUES
    ('tax-documents:create', 'TAX', 'Create tax documents'),
    ('tax-documents:post', 'TAX', 'Post tax documents'),
    ('tax-documents:cancel', 'TAX', 'Cancel tax documents'),
    ('e-invoices:submit', 'TAX', 'Submit e-invoices'),
    ('e-invoices:read', 'TAX', 'Read e-invoice submission status')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN' AND p.module = 'TAX'
ON CONFLICT (role_id, permission_id) DO NOTHING;
