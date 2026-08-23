INSERT INTO permissions (code, module, description)
VALUES
    ('tax:calculate', 'TAX', 'Calculate GST components'),
    ('tax:configure', 'TAX', 'Configure GST registrations and rates'),
    ('tax-documents:read', 'TAX', 'Read GST tax documents'),
    ('tax-documents:post', 'TAX', 'Post GST tax documents'),
    ('e-invoices:submit', 'TAX', 'Submit an e-invoice through the provider seam'),
    ('e-invoices:retry', 'TAX', 'Retry a failed e-invoice submission'),
    ('e-invoices:cancel', 'TAX', 'Cancel an e-invoice within provider rules')
ON CONFLICT (code) DO NOTHING;
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM roles r CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN' AND p.module = 'TAX'
ON CONFLICT (role_id, permission_id) DO NOTHING;
