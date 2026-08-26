-- This callback repairs the bootstrap gap between V88 and V501 without changing
-- either committed migration. V88 makes role_permissions.data_scope_id NOT NULL,
-- while V501 inserts permission mappings without naming the scope column.
--
-- The callback is idempotent and guarded so it is safe before the base schema
-- exists. New role-permission mappings therefore default to ORGANIZATION (id 2),
-- matching the V88 data-scope seed and existing scope policy.
DO $$
BEGIN
    IF to_regclass('role_permissions') IS NOT NULL
       AND EXISTS (
           SELECT 1
           FROM pg_attribute
           WHERE attrelid = to_regclass('role_permissions')
             AND attname = 'data_scope_id'
             AND NOT attisdropped
       ) THEN
        ALTER TABLE role_permissions
            ALTER COLUMN data_scope_id SET DEFAULT 2;
    END IF;
END
$$;

-- flyway:executeInTransaction=false

-- The callback must remain side-effect limited to the compatibility default.
-- Existing migration files remain immutable.
