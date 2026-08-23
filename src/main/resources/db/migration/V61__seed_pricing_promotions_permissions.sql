INSERT INTO permissions (code, module, description)
VALUES
    ('price-lists:access', 'PRICING', 'List store price lists'),
    ('price-lists:create', 'PRICING', 'Create store price lists'),
    ('price-lists:read', 'PRICING', 'Read store price lists'),
    ('price-lists:update', 'PRICING', 'Update price lists and tiers'),
    ('pricing:calculate', 'PRICING', 'Calculate applicable prices and promotions'),
    ('promotions:access', 'PRICING', 'List promotions'),
    ('promotions:create', 'PRICING', 'Create promotions'),
    ('promotions:read', 'PRICING', 'Read promotions'),
    ('promotions:update', 'PRICING', 'Update promotions and rules')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module = 'PRICING'
ON CONFLICT (role_id, permission_id) DO NOTHING;
