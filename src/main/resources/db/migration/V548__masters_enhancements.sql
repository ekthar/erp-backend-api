-- Item: master-data enhancements for accounting, customer, supplier, and party masters.
-- Idempotent column additions (ADD COLUMN IF NOT EXISTS) so re-runs are safe.

-- =============================================================================
-- 1. Account groups: short display name
-- =============================================================================
ALTER TABLE account_groups ADD COLUMN IF NOT EXISTS short_name VARCHAR(30);

-- =============================================================================
-- 2. Customers: retail/wholesale attributes
--    (credit_limit and credit_days already exist from V1/V58 — not duplicated)
-- =============================================================================
ALTER TABLE customers ADD COLUMN IF NOT EXISTS customer_type VARCHAR(8) NOT NULL DEFAULT 'B2C';
ALTER TABLE customers ADD COLUMN IF NOT EXISTS bill_wise_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE customers ADD COLUMN IF NOT EXISTS route_code VARCHAR(40);
ALTER TABLE customers ADD COLUMN IF NOT EXISTS ecommerce_flag BOOLEAN NOT NULL DEFAULT FALSE;

-- =============================================================================
-- 3. Suppliers: procurement attributes
-- =============================================================================
ALTER TABLE suppliers ADD COLUMN IF NOT EXISTS bill_wise_enabled BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE suppliers ADD COLUMN IF NOT EXISTS route_code VARCHAR(40);
ALTER TABLE suppliers ADD COLUMN IF NOT EXISTS supplier_type VARCHAR(8) NOT NULL DEFAULT 'B2B';

-- =============================================================================
-- 4. Party dual-role support
--    parties.party_type is VARCHAR(20) (fits 'BOTH') and carries no CHECK
--    constraint, so no DDL is required to admit the new dual-role value; the
--    PartyService application-layer gate is updated in code instead.
-- =============================================================================

-- =============================================================================
-- 5. Cost centers: optimistic-locking version column (audit columns created_by/
--    updated_by already exist from V97).
-- =============================================================================
ALTER TABLE cost_centers ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'ck_cost_centers_version_nonnegative'
    ) THEN
        ALTER TABLE cost_centers
            ADD CONSTRAINT ck_cost_centers_version_nonnegative CHECK (version >= 0);
    END IF;
END $$;
