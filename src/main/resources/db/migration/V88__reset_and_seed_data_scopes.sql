--------------------------------------------------------------------------------
-- 1. Temporarily clear references and truncate table with sequence reset
--------------------------------------------------------------------------------
ALTER TABLE role_permissions
    ALTER COLUMN data_scope_id DROP NOT NULL;
-- Clear role_permissions scope links if any exist to allow clean truncation
UPDATE role_permissions SET data_scope_id = NULL;

-- Truncate data_scopes table and reset BIGSERIAL sequence to 1
TRUNCATE TABLE data_scopes RESTART IDENTITY CASCADE;

--------------------------------------------------------------------------------
-- 2. Seed all data scopes in hierarchical order
--------------------------------------------------------------------------------
INSERT INTO data_scopes (id, code, name, description) VALUES
(1, 'ALL', 'All Records', 'Access all records across all organizations (System Superadmin)'),
(2, 'ORGANIZATION', 'Organization Level', 'Access all records within the authenticated organization'),
(3, 'DEPARTMENT', 'Department Level', 'Access all records within the authenticated user department'),
(4, 'CREATED_OR_ASSIGNED', 'Created By or Assigned To', 'Access records created by OR assigned to the authenticated user'),
(5, 'CREATED_BY', 'Created By User', 'Access only records created by the authenticated user'),
(6, 'ASSIGNED_TO', 'Assigned To User', 'Access only records assigned to the authenticated user');

-- Adjust sequence current value to align with inserted explicit IDs
SELECT setval(pg_get_serial_sequence('data_scopes', 'id'), 6, true);

--------------------------------------------------------------------------------
-- 3. Re-link default data scope (ORGANIZATION = ID 2) for existing role_permissions
--------------------------------------------------------------------------------
UPDATE role_permissions
SET data_scope_id = 2
WHERE data_scope_id IS NULL;

-- Ensure constraint is strictly enforced
ALTER TABLE role_permissions
    ALTER COLUMN data_scope_id SET NOT NULL;