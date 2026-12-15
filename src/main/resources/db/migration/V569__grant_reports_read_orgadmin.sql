-- The backoffice dashboard composes operational and accounting reports behind the
-- reports:read permission (seeded in V510, previously held only by SUPERADMIN).
-- The workspace admin and accountant need it to load GET /api/v1/reports/dashboard-overview.
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
         CROSS JOIN permissions p
WHERE r.code IN ('ORGADMIN', 'ACCOUNTANT')
  AND p.code = 'reports:read'
ON CONFLICT (role_id, permission_id) DO NOTHING;
