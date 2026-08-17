-- Add unique code column to roles table
ALTER TABLE roles
    ADD COLUMN code VARCHAR(50) UNIQUE;

-- Populate existing rows with normalized uppercase code values
UPDATE roles SET code = 'SUPERADMIN' WHERE id = 1;
UPDATE roles SET code = 'ORGADMIN' WHERE id = 2;
UPDATE roles SET code = 'STOREMANAGER' WHERE id = 3;
UPDATE roles SET code = 'CASHIER' WHERE id = 4;
UPDATE roles SET code = 'INVENTORYMGR' WHERE id = 5;
UPDATE roles SET code = 'ACCOUNTANT' WHERE id = 6;
UPDATE roles SET code = 'KITCHENSTAFF' WHERE id = 7;
UPDATE roles SET code = 'TECHNICIAN' WHERE id = 8;

-- Enforce NOT NULL constraint after populating existing rows
ALTER TABLE roles
    ALTER COLUMN code SET NOT NULL;