INSERT INTO permissions (code, module, description)
VALUES
    ('sales:access', 'SALES', 'List sales history'),
    ('sales:create', 'SALES', 'Create sales drafts'),
    ('sales:read', 'SALES', 'Read sale details'),
    ('sales:complete', 'SALES', 'Complete sales and capture payments'),
    ('sales:void', 'SALES', 'Void draft or payment-failed sales'),
    ('sales:return', 'SALES', 'Create full or partial returns for completed sales')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'SALES'
ON CONFLICT (role_id, permission_id) DO NOTHING;
