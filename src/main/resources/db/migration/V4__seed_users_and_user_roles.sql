-- Migration: Seed Initial Users and User Roles
-- Version: V4

-- 1. Seed Users for each core role
INSERT INTO users (organization_id, username, password_hash, display_name, is_active, created_at, updated_at)
VALUES
    (1, 'superadmin',      '$2a$10$e8R6.V/W3yXnU5u6rFp5.u12Xm6tK6D.B6aX3S3gJ3zS1M8A7K4mK', 'Super Admin User',      TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'orgadmin',        '$2a$10$e8R6.V/W3yXnU5u6rFp5.u12Xm6tK6D.B6aX3S3gJ3zS1M8A7K4mK', 'Organization Admin',    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'storemanager',    '$2a$10$e8R6.V/W3yXnU5u6rFp5.u12Xm6tK6D.B6aX3S3gJ3zS1M8A7K4mK', 'Store Manager User',    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'cashier',         '$2a$10$e8R6.V/W3yXnU5u6rFp5.u12Xm6tK6D.B6aX3S3gJ3zS1M8A7K4mK', 'POS Cashier User',     TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'inventorymgr',    '$2a$10$e8R6.V/W3yXnU5u6rFp5.u12Xm6tK6D.B6aX3S3gJ3zS1M8A7K4mK', 'Inventory Manager',     TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'accountant',      '$2a$10$e8R6.V/W3yXnU5u6rFp5.u12Xm6tK6D.B6aX3S3gJ3zS1M8A7K4mK', 'Lead Accountant',       TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'kitchenstaff',    '$2a$10$e8R6.V/W3yXnU5u6rFp5.u12Xm6tK6D.B6aX3S3gJ3zS1M8A7K4mK', 'Kitchen Chef',          TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP),
    ( 1, 'technician',      '$2a$10$e8R6.V/W3yXnU5u6rFp5.u12Xm6tK6D.B6aX3S3gJ3zS1M8A7K4mK', 'Service Technician',    TRUE, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
    ON CONFLICT (id) DO NOTHING;

-- Reset sequence to ensure future auto-generated user IDs start after 8
SELECT setval('users_id_seq', (SELECT MAX(id) FROM users));

-- 2. Seed User-Role Mappings
INSERT INTO user_roles (user_id, role_id, created_at)
VALUES
    (1, 1, CURRENT_TIMESTAMP), -- superadmin   -> SUPER_ADMIN
    (2, 2, CURRENT_TIMESTAMP), -- orgadmin     -> ORG_ADMIN
    (3, 3, CURRENT_TIMESTAMP), -- storemanager -> STORE_MANAGER
    (4, 4, CURRENT_TIMESTAMP), -- cashier      -> CASHIER
    (5, 5, CURRENT_TIMESTAMP), -- inventorymgr -> INVENTORY_MANAGER
    (6, 6, CURRENT_TIMESTAMP), -- accountant   -> ACCOUNTANT
    (7, 7, CURRENT_TIMESTAMP), -- kitchenstaff -> KITCHEN_STAFF
    (8, 8, CURRENT_TIMESTAMP)  -- technician   -> SERVICE_TECHNICIAN
    ON CONFLICT (user_id, role_id) DO NOTHING;