-- Migration: Seed System Roles and Base System Account
-- Version: V3

-- 1. Create Default System/Seed Organization (if not existing)
INSERT INTO organizations ( code, name, legal_name, base_currency, is_active, created_at, updated_at)
VALUES ('ORG-001','Default Organization', 'Default Organization', 'INR', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
    ON CONFLICT (id) DO NOTHING;

-- 2. Create Default Store (if not existing)
INSERT INTO stores ( organization_id, name, code, is_active, created_at, updated_at)
VALUES (1, 'Main Branch', 'STORE-001', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
    ON CONFLICT (id) DO NOTHING;

-- 3. Seed System Roles
INSERT INTO roles (organization_id, name, is_system, created_at, updated_at)
VALUES
    ( 1, 'Super Administrator',TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (1, 'Organization Admin', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (1, 'Store Manager', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (1, 'POS Cashier', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (1, 'Inventory Manager', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'Financial Accountant', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    (1, 'Kitchen Staff',  TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'Service Technician', TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
    ON CONFLICT (id) DO NOTHING;

-- Reset sequence to prevent ID collision for future user-generated roles
SELECT setval('roles_id_seq', (SELECT MAX(id) FROM roles));