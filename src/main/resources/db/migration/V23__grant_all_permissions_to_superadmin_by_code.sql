-- Make role permission grants consistent across seeds.
-- Earlier seeds hard-code role_id = 1 (V8) while module seeds grant by code.
-- Re-grant everything to the role whose code is SUPERADMIN, regardless of id,
-- so the two strategies cannot drift apart.

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
    ON CONFLICT (role_id, permission_id) DO NOTHING;