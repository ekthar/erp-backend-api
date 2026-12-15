-- V524: enforce the audit-column baseline on user-driven master tables.
--
-- Backend Development Standards §7 requires `created_by BIGINT NOT NULL` on core
-- operational tables. V93 added the column as nullable (with a superadmin backfill)
-- to stay permissive while the audit rollout landed. This migration backfills any
-- remaining NULLs with the seeded SUPERADMIN id (1, from V4 — the same convention
-- V93 used) and flips the column to NOT NULL.
--
-- Scope is deliberately limited to the master/catalog tables V93 touched, i.e.
-- tables written exclusively through authenticated CRUD service paths. System-
-- driven tables (outbox_events, reporting read models, sync queues) intentionally
-- keep a nullable actor: they are derived/rebuildable or written without a user
-- context, which is documented as deviation #3 in docs/architecture/standards-compliance.md.
--
-- Idempotent: each table is only altered when the column exists and is nullable.

DO $$
DECLARE
    tbl TEXT;
BEGIN
    FOREACH tbl IN ARRAY ARRAY[
        'brands',
        'coupons',
        'customer_groups',
        'gst_registrations',
        'organizations',
        'parties',
        'payment_methods',
        'price_lists',
        'product_categories',
        'product_units',
        'product_variants',
        'products',
        'promotions',
        'stores',
        'tax_categories',
        'tax_rates',
        'units',
        'warehouse_locations',
        'warehouses'
    ]
    LOOP
        IF EXISTS (
            SELECT 1
            FROM information_schema.columns
            WHERE table_schema = 'public'
              AND table_name = tbl
              AND column_name = 'created_by'
              AND is_nullable = 'YES'
        ) THEN
            EXECUTE format('UPDATE %I SET created_by = 1 WHERE created_by IS NULL', tbl);
            EXECUTE format('ALTER TABLE %I ALTER COLUMN created_by SET NOT NULL', tbl);
        END IF;
    END LOOP;
END $$;
