INSERT INTO permissions (code, module, description)
VALUES
    ('customers:access', 'CUSTOMERS', 'List customers'),
    ('customers:create', 'CUSTOMERS', 'Create customers'),
    ('customers:read', 'CUSTOMERS', 'Read customer details'),
    ('customers:update', 'CUSTOMERS', 'Update customer details and addresses'),
    ('customers:activate', 'CUSTOMERS', 'Activate customers'),
    ('customers:deactivate', 'CUSTOMERS', 'Deactivate customers'),
    ('customer-groups:create', 'CUSTOMERS', 'Create customer groups'),
    ('customer-groups:access', 'CUSTOMERS', 'List customer groups'),
    ('customer-groups:read', 'CUSTOMERS', 'Read customer groups'),
    ('customer-groups:update', 'CUSTOMERS', 'Update customer groups'),
    ('loyalty:create', 'LOYALTY', 'Create loyalty accounts'),
    ('loyalty:read', 'LOYALTY', 'Read loyalty accounts and history'),
    ('loyalty:adjust', 'LOYALTY', 'Adjust loyalty balances'),
    ('coupons:access', 'COUPONS', 'List coupons'),
    ('coupons:create', 'COUPONS', 'Create coupons'),
    ('coupons:read', 'COUPONS', 'Read coupons'),
    ('coupons:update', 'COUPONS', 'Update coupons'),
    ('coupons:validate', 'COUPONS', 'Validate coupons'),
    ('coupons:redeem', 'COUPONS', 'Redeem coupons')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.module IN ('CUSTOMERS', 'LOYALTY', 'COUPONS')
ON CONFLICT (role_id, permission_id) DO NOTHING;
