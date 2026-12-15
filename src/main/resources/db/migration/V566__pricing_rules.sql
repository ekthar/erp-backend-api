-- V566: Condition -> action pricing rules engine (standalone additive capability
-- inside the pricing module, com.none.erp.pricing.rules).
--
-- pricing_rules stores one declarative rule per row:
--   condition_json : JSON condition DSL, {"all":[<cond>...]} / {"any":[<cond>...]},
--                    leaves like {"attr":"product.categoryId","op":"in","values":[..]}.
--                    Validated by the Java parser at write time; stored verbatim.
--   action_json    : JSON action, {"type":"PERCENT_OFF","value":10} |
--                    {"type":"AMOUNT_OFF","value":50} |
--                    {"type":"PRICE_OVERRIDE","value":99.5} |
--                    {"type":"BUNDLE_PRICE","value":199}.
--   priority       : lower runs first when the evaluator walks candidate rules.
--   stop_on_match  : when a matching rule has this flag, lower-priority rules are
--                    skipped for that evaluation.
--   start_at/end_at: optional validity window (both inclusive bounds on match day
--                    semantics: a rule applies when start_at <= at <= end_at).
--   status         : ACTIVE rules are picked up by scheduled evaluations; INACTIVE
--                    rules are kept for editing/preview by explicit id only.
--   version        : optimistic-lock counter (409 on concurrent modification),
--                    also version-checked by the /reorder endpoint.
--
-- Additive only: no existing rows or schema are modified.

CREATE TABLE pricing_rules (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    name VARCHAR(120) NOT NULL,
    priority INT NOT NULL DEFAULT 100,
    status VARCHAR(12) NOT NULL DEFAULT 'ACTIVE',
    start_at TIMESTAMPTZ,
    end_at TIMESTAMPTZ,
    condition_json JSONB NOT NULL,
    action_json JSONB NOT NULL,
    stop_on_match BOOLEAN NOT NULL DEFAULT FALSE,
    version BIGINT NOT NULL DEFAULT 0,
    created_by BIGINT,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT chk_pricing_rules_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_pricing_rules_priority CHECK (priority >= 0),
    -- A bounded window must be well formed; open-ended windows (either bound null) are fine.
    CONSTRAINT chk_pricing_rules_window CHECK (start_at IS NULL OR end_at IS NULL OR end_at > start_at),
    CONSTRAINT fk_pricing_rules_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    CONSTRAINT fk_pricing_rules_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_pricing_rules_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL
);

-- Covers the evaluator's candidate fetch: ACTIVE rules for an organization walked
-- in priority order (lower priority value first).
CREATE INDEX idx_pricing_rules_org_status_priority ON pricing_rules (organization_id, status, priority);

-- =============================================================================
-- Seed the pricing rules engine permissions (read + manage) for the PRICING
-- module. Mirrors the V542/V555 seeding pattern: SUPERADMIN without a data
-- scope, ORGADMIN with data_scope_id 2 (organization scope).
--   pricing:rules:read   -> view rules and run /preview evaluations
--   pricing:rules:manage -> create/update/delete rules, activate/deactivate, reorder
-- =============================================================================

-- 1. Insert the permission codes
INSERT INTO permissions (code, module, description)
VALUES
    ('pricing:rules:read',   'PRICING', 'View pricing rules and run preview evaluations of the condition DSL'),
    ('pricing:rules:manage', 'PRICING', 'Create, update, delete, activate/deactivate, and reorder pricing rules')
ON CONFLICT (code) DO NOTHING;

-- 2. Assign both permissions to 'SUPERADMIN'
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('pricing:rules:read', 'pricing:rules:manage')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- 3. Assign both permissions to 'ORGADMIN' (data scope 2, mirroring V87/V555)
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'ORGADMIN'
  AND p.code IN ('pricing:rules:read', 'pricing:rules:manage')
ON CONFLICT (role_id, permission_id) DO NOTHING;
