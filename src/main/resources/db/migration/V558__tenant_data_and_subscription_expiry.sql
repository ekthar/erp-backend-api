-- =============================================================================
-- V558: Tenant data export / DPDP erasure + subscription expiry enforcement
-- =============================================================================
-- 1. subscriptions.status becomes a real CHECK constraint (V99 documented the
--    legal values only in a comment; EXPIRED is included so the new
--    SubscriptionExpiryJob can transition lapsed trials into it).
-- 2. tenant_erasure_log: DPDP erasure marker written by the tenantdata module
--    when a super administrator erases a tenant (PII redaction with financial
--    rows retained for legal retention). UNIQUE(organization_id) makes erasure
--    a one-shot operation per tenant.
-- 3. Permissions: 'tenantdata:export' (SUPERADMIN + ORGADMIN) and
--    'tenantdata:manage' (SUPERADMIN only — erasure is a super-admin action;
--    the service re-checks CurrentUserContext.isSuperAdmin() and answers 403
--    for anyone else holding the authority by accident).
-- =============================================================================

-- 1. Enforce the documented subscription status vocabulary -------------------
ALTER TABLE subscriptions
    DROP CONSTRAINT IF EXISTS ck_subscriptions_status;
ALTER TABLE subscriptions
    ADD CONSTRAINT ck_subscriptions_status
    CHECK (status IN ('TRIALING', 'ACTIVE', 'PAST_DUE', 'CANCELLED', 'EXPIRED'));

-- 2. Erasure marker table ----------------------------------------------------
CREATE TABLE tenant_erasure_log (
    id BIGINT PRIMARY KEY GENERATED ALWAYS AS IDENTITY,
    organization_id BIGINT NOT NULL,
    requested_by BIGINT NOT NULL,
    completed_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    summary JSONB NOT NULL,
    CONSTRAINT uk_tenant_erasure_log_org UNIQUE (organization_id)
);

-- 3. Permission seeds ---------------------------------------------------------
INSERT INTO permissions (code, module, description)
VALUES
    ('tenantdata:export', 'TENANT_DATA', 'Export the organization''s tenant data as a JSON archive'),
    ('tenantdata:manage', 'TENANT_DATA', 'Execute a DPDP tenant data erasure for an organization')
ON CONFLICT (code) DO NOTHING;

-- SUPERADMIN: both codes (data scope 2, mirroring V542)
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('tenantdata:export', 'tenantdata:manage')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- ORGADMIN: export only — erasure is super-admin-only (data scope 2, mirroring V555)
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'ORGADMIN'
  AND p.code IN ('tenantdata:export')
ON CONFLICT (role_id, permission_id) DO NOTHING;
