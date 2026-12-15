-- =============================================================================
-- V555: Seed the register day-close verification permission
-- =============================================================================
-- Verifying a closed register session (PENDING_VERIFICATION -> VERIFIED) is a
-- distinct back-office action from closing the POS session itself, so it gets
-- its own permission code. The day-report endpoint reuses the existing
-- 'register-sessions:read' permission and variance posting reuses the existing
-- 'register-sessions:update' permission ("Close register shift session and
-- reconcile cash variance"), so no additional codes are seeded here.
-- =============================================================================

-- 1. Insert the verification permission for the REGISTERS module
INSERT INTO permissions (code, module, description)
VALUES
    ('register-sessions:verify', 'REGISTERS', 'Verify a closed register session day close before variance posting')
    ON CONFLICT (code) DO NOTHING;

-- 2. Assign the permission to 'SUPERADMIN'
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('register-sessions:verify')
    ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 3. Assign the permission to 'ORGADMIN' (data scope 2, mirroring V87)
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'ORGADMIN'
  AND p.code IN ('register-sessions:verify')
    ON CONFLICT (role_id, permission_id) DO NOTHING;
