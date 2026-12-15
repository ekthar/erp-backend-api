-- V567: Business units — a franchise/multi-brand layer INSIDE one organization.
--
-- A business unit (e.g. "Brand A", "North Franchise") groups stores belonging to the
-- same organization, enabling per-brand reporting and management. Units may nest ONE
-- level (a parent unit grouping child units); deeper hierarchies and cycles are
-- rejected in application code (parent must itself be a root unit, and parent
-- assignment validates the ancestor chain).
--
-- stores.business_unit_id is a NULLABLE additive link: stores keep working untouched
-- when no business unit is assigned.
--
-- reporting_sales_by_business_unit is a convenience read-model view joining the
-- reporting-owned daily sales summary to stores so the report engine (single-table
-- FieldCatalog) can aggregate per business unit without any projection/event change.
--
-- Additive only: no existing rows or schema are modified.

CREATE TABLE business_units (
    id BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL,
    code VARCHAR(30) NOT NULL,
    name VARCHAR(150) NOT NULL,
    parent_id BIGINT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    version BIGINT NOT NULL DEFAULT 0,
    -- created_by NOT NULL per Backend Development Standards §7 / V524: user-driven
    -- master table written exclusively through the authenticated CRUD service path.
    created_by BIGINT NOT NULL,
    updated_by BIGINT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT uq_business_units_org_code UNIQUE (organization_id, code),
    CONSTRAINT fk_business_units_organization FOREIGN KEY (organization_id) REFERENCES organizations (id),
    -- Self-reference for one level of nesting (parent units are root units, enforced in code).
    CONSTRAINT fk_business_units_parent FOREIGN KEY (parent_id) REFERENCES business_units (id),
    CONSTRAINT fk_business_units_created_by FOREIGN KEY (created_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT fk_business_units_updated_by FOREIGN KEY (updated_by) REFERENCES users (id) ON DELETE SET NULL,
    CONSTRAINT chk_business_units_self_parent CHECK (parent_id IS NULL OR parent_id <> id)
);

CREATE INDEX idx_business_units_org ON business_units (organization_id);
CREATE INDEX idx_business_units_org_parent ON business_units (organization_id, parent_id);

-- Additive nullable link from stores to their business unit.
ALTER TABLE stores ADD COLUMN IF NOT EXISTS business_unit_id BIGINT REFERENCES business_units (id);
CREATE INDEX IF NOT EXISTS idx_stores_org_business_unit ON stores (organization_id, business_unit_id);

-- Read model for the report engine: daily sales rows tagged with their store's
-- business unit (NULL when the store is unassigned). LEFT JOIN keeps unassigned
-- stores in scope so per-unit aggregation can coexist with an "unassigned" bucket.
CREATE OR REPLACE VIEW reporting_sales_by_business_unit AS
SELECT d.id,
       d.organization_id,
       s.business_unit_id,
       d.store_id,
       d.business_date,
       d.currency,
       d.sale_count,
       d.gross_amount,
       d.discount_amount,
       d.tax_amount,
       d.net_amount,
       d.created_at,
       d.updated_at
FROM reporting_daily_sales_summary d
LEFT JOIN stores s ON s.id = d.store_id;

-- Permission set for the business unit CRUD/assign API (V542/V555 pattern).
INSERT INTO permissions (code, module, description)
VALUES
    ('org:business-units:read', 'ORGANIZATION', 'View business units and the business unit tree'),
    ('org:business-units:manage', 'ORGANIZATION', 'Create, update, activate, deactivate and delete business units')
ON CONFLICT (code) DO NOTHING;

-- SUPERADMIN gets both codes (no data scope restriction).
INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code IN ('org:business-units:read', 'org:business-units:manage')
ON CONFLICT (role_id, permission_id) DO NOTHING;

-- ORGADMIN gets both codes with the ORGANIZATION data scope (data_scope_id 2, mirroring V87/V555).
INSERT INTO role_permissions (role_id, permission_id, data_scope_id)
SELECT r.id, p.id, 2
FROM roles r
         CROSS JOIN permissions p
WHERE r.code = 'ORGADMIN'
  AND p.code IN ('org:business-units:read', 'org:business-units:manage')
ON CONFLICT (role_id, permission_id) DO NOTHING;
