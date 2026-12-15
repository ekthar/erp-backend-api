-- Service-job and restaurant backend modules (former "optional ERP"). User-facing POS UI
-- remains intentionally excluded. The tables are owned by the servicejob and restaurant
-- modules; attendance/salary tables are owned by the employee module.
-- V1 already creates 7 of these tables store-scoped (service_jobs, service_job_lines,
-- restaurant_tables, restaurant_orders, kitchen_orders, employees_attendance, salary_runs).
-- This migration patches those tables to add org-scoped columns and constraints required by
-- ServiceJobService / RestaurantService, and creates the 2 tables that did not exist in V1:
-- restaurant_order_lines and employee_attendance (singular, daily attendance) which is
-- deliberately distinct from V1's employees_attendance (plural, punch logs).

-- =============================================================================
-- 1. service_jobs — add org-scoped columns, relax V1 NOT NULLs that the service does not populate
-- =============================================================================
ALTER TABLE service_jobs ADD COLUMN IF NOT EXISTS organization_id BIGINT;
ALTER TABLE service_jobs ADD COLUMN IF NOT EXISTS description VARCHAR(500);
ALTER TABLE service_jobs ADD COLUMN IF NOT EXISTS opened_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE service_jobs ADD COLUMN IF NOT EXISTS closed_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE service_jobs ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE service_jobs ADD COLUMN IF NOT EXISTS updated_by BIGINT;

-- Backfill organization_id from stores when service_jobs was created store-scoped
UPDATE service_jobs sj
   SET organization_id = s.organization_id
  FROM stores s
 WHERE sj.organization_id IS NULL
   AND sj.store_id = s.id;

-- Backfill description from V1's complaint where needed
UPDATE service_jobs SET description = COALESCE(description, complaint, 'N/A') WHERE description IS NULL;

-- Backfill opened_at from received_at where needed
UPDATE service_jobs SET opened_at = COALESCE(opened_at, received_at, CURRENT_TIMESTAMP) WHERE opened_at IS NULL;

-- Relax V1 NOT NULLs that OptionalErpService does not set (store_id, complaint)
-- Keep data if already present; allow service to insert org-scoped rows without store_id
ALTER TABLE service_jobs ALTER COLUMN store_id DROP NOT NULL;
ALTER TABLE service_jobs ALTER COLUMN complaint DROP NOT NULL;
ALTER TABLE service_jobs ALTER COLUMN customer_id DROP NOT NULL;

-- Enforce defaults after backfill
ALTER TABLE service_jobs ALTER COLUMN opened_at SET DEFAULT CURRENT_TIMESTAMP;

-- Add FK and constraints idempotently
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_service_jobs_organization') THEN
    ALTER TABLE service_jobs ADD CONSTRAINT fk_service_jobs_organization
      FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_service_jobs_created_by') THEN
    ALTER TABLE service_jobs ADD CONSTRAINT fk_service_jobs_created_by
      FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_service_jobs_updated_by') THEN
    ALTER TABLE service_jobs ADD CONSTRAINT fk_service_jobs_updated_by
      FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_service_jobs_org_no') THEN
    ALTER TABLE service_jobs ADD CONSTRAINT uk_service_jobs_org_no UNIQUE (organization_id, job_no);
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_service_jobs_status') THEN
    ALTER TABLE service_jobs ADD CONSTRAINT chk_service_jobs_status
      CHECK (status IN ('OPEN','IN_PROGRESS','READY','CLOSED','CANCELLED','RECEIVED','DIAGNOSING','DELIVERED'));
  END IF;
END $$;

-- =============================================================================
-- 2. service_job_lines — add missing checks (table already exists in V1)
-- =============================================================================
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_service_job_line_quantity') THEN
    ALTER TABLE service_job_lines ADD CONSTRAINT chk_service_job_line_quantity CHECK (quantity > 0);
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_service_job_line_amount') THEN
    ALTER TABLE service_job_lines ADD CONSTRAINT chk_service_job_line_amount CHECK (amount >= 0);
  END IF;
END $$;

-- =============================================================================
-- 3. restaurant_tables — add organization_id
-- =============================================================================
ALTER TABLE restaurant_tables ADD COLUMN IF NOT EXISTS organization_id BIGINT;
UPDATE restaurant_tables rt
   SET organization_id = s.organization_id
  FROM stores s
 WHERE rt.organization_id IS NULL
   AND rt.store_id = s.id;

DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_restaurant_tables_organization') THEN
    ALTER TABLE restaurant_tables ADD CONSTRAINT fk_restaurant_tables_organization
      FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_restaurant_tables_org_code') THEN
    ALTER TABLE restaurant_tables ADD CONSTRAINT uk_restaurant_tables_org_code UNIQUE (organization_id, table_code);
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_restaurant_table_status') THEN
    ALTER TABLE restaurant_tables ADD CONSTRAINT chk_restaurant_table_status
      CHECK (status IN ('AVAILABLE','OCCUPIED','RESERVED','CLOSED','VACANT','CLEANING'));
  END IF;
END $$;

-- =============================================================================
-- 4. restaurant_orders — add org-scoped columns, relax V1 NOT NULLs
-- =============================================================================
ALTER TABLE restaurant_orders ADD COLUMN IF NOT EXISTS organization_id BIGINT;
ALTER TABLE restaurant_orders ADD COLUMN IF NOT EXISTS order_no VARCHAR(60);
ALTER TABLE restaurant_orders ADD COLUMN IF NOT EXISTS total DECIMAL(18,2);
ALTER TABLE restaurant_orders ADD COLUMN IF NOT EXISTS created_by BIGINT;

UPDATE restaurant_orders ro
   SET organization_id = s.organization_id
  FROM stores s
 WHERE ro.organization_id IS NULL
   AND ro.store_id = s.id;

UPDATE restaurant_orders SET order_no = COALESCE(order_no, token_no, 'RO-' || id::text) WHERE order_no IS NULL;
UPDATE restaurant_orders SET total = COALESCE(total, 0) WHERE total IS NULL;

ALTER TABLE restaurant_orders ALTER COLUMN store_id DROP NOT NULL;
ALTER TABLE restaurant_orders ALTER COLUMN register_session_id DROP NOT NULL;

DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_restaurant_orders_organization') THEN
    ALTER TABLE restaurant_orders ADD CONSTRAINT fk_restaurant_orders_organization
      FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_restaurant_orders_created_by') THEN
    ALTER TABLE restaurant_orders ADD CONSTRAINT fk_restaurant_orders_created_by
      FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_restaurant_orders_org_no') THEN
    ALTER TABLE restaurant_orders ADD CONSTRAINT uk_restaurant_orders_org_no UNIQUE (organization_id, order_no);
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_restaurant_order_status') THEN
    ALTER TABLE restaurant_orders ADD CONSTRAINT chk_restaurant_order_status
      CHECK (status IN ('OPEN','SENT','PREPARING','READY','SERVED','CLOSED','CANCELLED','IN_KITCHEN','BILLED'));
  END IF;
END $$;

-- =============================================================================
-- 5. restaurant_order_lines — NEW table (did not exist in V1)
-- =============================================================================
CREATE TABLE IF NOT EXISTS restaurant_order_lines (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    order_id BIGINT NOT NULL REFERENCES restaurant_orders(id) ON DELETE CASCADE,
    product_id BIGINT,
    description VARCHAR(300) NOT NULL,
    quantity DECIMAL(18,6) NOT NULL,
    unit_price DECIMAL(18,2) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    CONSTRAINT chk_restaurant_order_line_quantity CHECK (quantity > 0),
    CONSTRAINT chk_restaurant_order_line_price CHECK (unit_price >= 0)
);

-- =============================================================================
-- 6. kitchen_orders — add organization_id + started_at
-- =============================================================================
ALTER TABLE kitchen_orders ADD COLUMN IF NOT EXISTS organization_id BIGINT;
ALTER TABLE kitchen_orders ADD COLUMN IF NOT EXISTS started_at TIMESTAMP WITH TIME ZONE;

UPDATE kitchen_orders ko
   SET organization_id = s.organization_id
  FROM restaurant_orders ro
  JOIN stores s ON s.id = ro.store_id
 WHERE ko.organization_id IS NULL
   AND ko.restaurant_order_id = ro.id;

DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_kitchen_orders_organization') THEN
    ALTER TABLE kitchen_orders ADD CONSTRAINT fk_kitchen_orders_organization
      FOREIGN KEY (organization_id) REFERENCES organizations(id) ON DELETE RESTRICT;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_kitchen_order_status') THEN
    ALTER TABLE kitchen_orders ADD CONSTRAINT chk_kitchen_order_status
      CHECK (status IN ('NEW','PREPARING','READY','CANCELLED','PENDING','DELIVERED'));
  END IF;
END $$;

-- =============================================================================
-- 7. employee_attendance (singular, daily) — NEW table distinct from V1's employees_attendance (plural, punch logs)
-- =============================================================================
CREATE TABLE IF NOT EXISTS employee_attendance (
    id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations(id) ON DELETE RESTRICT,
    employee_id BIGINT NOT NULL,
    attendance_date DATE NOT NULL,
    check_in TIMESTAMP WITH TIME ZONE,
    check_out TIMESTAMP WITH TIME ZONE,
    status VARCHAR(20) NOT NULL DEFAULT 'PRESENT',
    notes VARCHAR(300),
    created_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    updated_by BIGINT REFERENCES users(id) ON DELETE SET NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_employee_attendance_org_employee_date UNIQUE (organization_id, employee_id, attendance_date),
    CONSTRAINT chk_employee_attendance_status CHECK (status IN ('PRESENT','ABSENT','LEAVE','HALF_DAY'))
);

-- =============================================================================
-- 8. salary_runs — add audit columns missing from V1
-- =============================================================================
ALTER TABLE salary_runs ADD COLUMN IF NOT EXISTS created_by BIGINT;
ALTER TABLE salary_runs ADD COLUMN IF NOT EXISTS updated_by BIGINT;
ALTER TABLE salary_runs ADD COLUMN IF NOT EXISTS approved_by BIGINT;

DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_salary_runs_created_by') THEN
    ALTER TABLE salary_runs ADD CONSTRAINT fk_salary_runs_created_by FOREIGN KEY (created_by) REFERENCES users(id) ON DELETE SET NULL;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_salary_runs_updated_by') THEN
    ALTER TABLE salary_runs ADD CONSTRAINT fk_salary_runs_updated_by FOREIGN KEY (updated_by) REFERENCES users(id) ON DELETE SET NULL;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_salary_runs_approved_by') THEN
    ALTER TABLE salary_runs ADD CONSTRAINT fk_salary_runs_approved_by FOREIGN KEY (approved_by) REFERENCES users(id) ON DELETE SET NULL;
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'uk_salary_runs_org_period') THEN
    ALTER TABLE salary_runs ADD CONSTRAINT uk_salary_runs_org_period UNIQUE (organization_id, period_start, period_end);
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_salary_run_period') THEN
    ALTER TABLE salary_runs ADD CONSTRAINT chk_salary_run_period CHECK (period_end >= period_start);
  END IF;
END $$;
DO $$ BEGIN
  IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'chk_salary_run_status') THEN
    ALTER TABLE salary_runs ADD CONSTRAINT chk_salary_run_status CHECK (status IN ('DRAFT','APPROVED','POSTED','CANCELLED','PROCESSED','PAID'));
  END IF;
END $$;

-- Indexes for org-scoped queries (idempotent)
CREATE INDEX IF NOT EXISTS idx_service_jobs_org_status ON service_jobs(organization_id, status);
CREATE INDEX IF NOT EXISTS idx_service_jobs_org_no ON service_jobs(organization_id, job_no);
CREATE INDEX IF NOT EXISTS idx_restaurant_tables_org_code ON restaurant_tables(organization_id, table_code);
CREATE INDEX IF NOT EXISTS idx_restaurant_orders_org_status ON restaurant_orders(organization_id, status);
CREATE INDEX IF NOT EXISTS idx_restaurant_orders_org_no ON restaurant_orders(organization_id, order_no);
CREATE INDEX IF NOT EXISTS idx_kitchen_orders_org_status ON kitchen_orders(organization_id, status);
CREATE INDEX IF NOT EXISTS idx_employee_attendance_org_date ON employee_attendance(organization_id, attendance_date);
CREATE INDEX IF NOT EXISTS idx_salary_runs_org_period ON salary_runs(organization_id, period_start, period_end);
