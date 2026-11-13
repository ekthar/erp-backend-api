-- The workspace admin and accountant load the app shell and dashboard context on login:
-- /auth/me (session bootstrap), /stores (branch selector), /accounting/periods (FY selector),
-- and /organizations/{id} (workspace header). None of these were granted to ORGADMIN before,
-- so a signed-in workspace admin hit 403s on the dashboard shell.
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
         CROSS JOIN permissions p
WHERE r.code IN ('ORGADMIN', 'ACCOUNTANT')
  AND p.code IN ('auth:me', 'stores:read', 'organizations:view', 'accounting:read')
ON CONFLICT (role_id, permission_id) DO NOTHING;
