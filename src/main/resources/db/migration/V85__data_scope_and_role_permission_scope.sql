--------------------------------------------------------------------------------
-- 1. Create data_scopes lookup table
--------------------------------------------------------------------------------
CREATE TABLE data_scopes (
     id BIGSERIAL PRIMARY KEY,
     code VARCHAR(50) NOT NULL UNIQUE,          -- ALL, ORGANIZATION, CREATED_BY, ASSIGNED_TO
     name VARCHAR(100) NOT NULL,                 -- Human-readable label
     description VARCHAR(255),
     created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
     updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

--------------------------------------------------------------------------------
-- 2. Seed system data scopes
--------------------------------------------------------------------------------
INSERT INTO data_scopes (code, name, description) VALUES
('ALL', 'All Records', 'Access all records across all organizations (Superadmin level)'),
('ORGANIZATION', 'Organization Level', 'Access all records within the authenticated organization'),
('CREATED_BY', 'Created By User', 'Access only records created by the authenticated user'),
('ASSIGNED_TO', 'Assigned To User', 'Access only records assigned to the authenticated user');

--------------------------------------------------------------------------------
-- 3. Alter role_permissions table to reference data_scope
--------------------------------------------------------------------------------
ALTER TABLE role_permissions
    ADD COLUMN data_scope_id BIGINT;

-- Link foreign key constraint
ALTER TABLE role_permissions
    ADD CONSTRAINT fk_role_permissions_data_scope
        FOREIGN KEY (data_scope_id)
            REFERENCES data_scopes(id)
            ON DELETE RESTRICT;

-- Set default data_scope for existing mappings to 'ORGANIZATION'
UPDATE role_permissions
SET data_scope_id = (SELECT id FROM data_scopes WHERE code = 'ORGANIZATION')
WHERE data_scope_id IS NULL;

-- Make data_scope_id mandatory after populating defaults
ALTER TABLE role_permissions
    ALTER COLUMN data_scope_id SET NOT NULL;