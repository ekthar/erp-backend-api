-- =============================================================================
-- V557: Seed the session management permission.
-- =============================================================================
-- The /api/v1/sessions endpoints let a user view and revoke their own active
-- refresh sessions. It needs its own permission code because the existing AUTH
-- codes cover either the self profile (auth:me) or administrative force-logout
-- (auth:force-logout), neither of which expresses "manage own sessions".
-- Seeding follows the V542/V555 pattern: SUPERADMIN unconditionally, ORGADMIN
-- with data scope 2 (organization-wide).
-- =============================================================================

-- 1. Insert the permission for the AUTH module.
INSERT INTO permissions (code, module, description)
VALUES
    ('auth:sessions:manage', 'AUTH', 'List and revoke own active sessions')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign the permission to 'SUPERADMIN'.
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code = 'auth:sessions:manage'
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 3. Assign the permission to 'ORGADMIN' (data scope 2, mirroring V555).
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'ORGADMIN'
  AND p.code = 'auth:sessions:manage'
ON CONFLICT (role_id, permission_id) DO NOTHING;
