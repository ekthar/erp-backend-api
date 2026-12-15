-- =============================================================================
-- Migration: Repair constraints dropped by table-rebuild migrations
--
-- V9 (users) and V22 (payments) rebuilt their tables with DROP ... CASCADE,
-- which silently dropped child foreign keys. V29 declared ON DELETE SET NULL
-- on a NOT NULL column (registers.created_by). V1 left payments/refunds
-- without indexes after the rebuilds, and neither register sessions nor tax
-- documents enforce their "one active row" invariant.
--
-- This migration recreates the dropped objects and adds the missing partial
-- unique indexes, deduplicating any existing violations first (delete-keep-
-- latest with a NOTICE) so the indexes can always be created.
-- =============================================================================

-- -----------------------------------------------------------------------------
-- 1. Recreate FK user_roles.user_id -> users(id)
--    (dropped by V9 `DROP TABLE users CASCADE`; original definition V2:
--    ON DELETE CASCADE)
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_user_roles_user') THEN
        ALTER TABLE user_roles
            ADD CONSTRAINT fk_user_roles_user
                FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 2. Recreate FK payment_transactions.payment_id -> payments(id)
--    (dropped by V22 `DROP TABLE payments CASCADE`; original definition V2:
--    ON DELETE CASCADE)
-- -----------------------------------------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_payment_transactions_payment') THEN
        ALTER TABLE payment_transactions
            ADD CONSTRAINT fk_payment_transactions_payment
                FOREIGN KEY (payment_id) REFERENCES payments(id) ON DELETE CASCADE;
    END IF;
END $$;

-- -----------------------------------------------------------------------------
-- 3. Recreate indexes lost by the V9/V22 table rebuilds (originals V1)
-- -----------------------------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_payments_sale_id ON payments(sale_id);
CREATE INDEX IF NOT EXISTS idx_payments_method_id ON payments(payment_method_id);
CREATE INDEX IF NOT EXISTS idx_refunds_sale_id ON refunds(sale_id);
CREATE INDEX IF NOT EXISTS idx_refunds_payment_id ON refunds(payment_id);

-- -----------------------------------------------------------------------------
-- 4. registers.created_by must be nullable
--    (V29 declared fk_registers_created_by ... ON DELETE SET NULL on a
--    NOT NULL column, so the SET NULL action could never fire)
-- -----------------------------------------------------------------------------
ALTER TABLE registers ALTER COLUMN created_by DROP NOT NULL;

-- -----------------------------------------------------------------------------
-- 5. payments.status length consistency with V26 refunds (VARCHAR(25))
-- -----------------------------------------------------------------------------
ALTER TABLE payments ALTER COLUMN status TYPE VARCHAR(25);

-- -----------------------------------------------------------------------------
-- 6. One open register session per register:
--    deduplicate existing open sessions per register (keep the latest id),
--    raise a NOTICE with the removed row count, then add the partial unique
--    index.
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    removed_count BIGINT;
BEGIN
    WITH ranked AS (
        SELECT id,
               row_number() OVER (
                   PARTITION BY register_id
                   ORDER BY id DESC
               ) AS rn
        FROM register_sessions
        WHERE closed_at IS NULL
    ), removed AS (
        DELETE FROM register_sessions
        WHERE closed_at IS NULL
          AND id IN (SELECT id FROM ranked WHERE rn > 1)
        RETURNING 1
    )
    SELECT count(*) INTO removed_count FROM removed;

    IF removed_count > 0 THEN
        RAISE NOTICE 'uk_register_sessions_open: removed % duplicate open register_sessions row(s) (kept the latest per register)', removed_count;
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_register_sessions_open
    ON register_sessions(register_id)
    WHERE closed_at IS NULL;

-- -----------------------------------------------------------------------------
-- 7. One non-voided tax document per sale:
--    tax_documents.status is GENERATED / POSTED / CANCELLED (V1:1206 and the
--    TaxDocumentStatus enum); CANCELLED is the "voided" state, so the active
--    predicate is status <> 'CANCELLED'. Deduplicate existing violations
--    first (keep the latest id), then add the partial unique index.
-- -----------------------------------------------------------------------------
DO $$
DECLARE
    removed_count BIGINT;
BEGIN
    WITH ranked AS (
        SELECT id,
               row_number() OVER (
                   PARTITION BY sale_id
                   ORDER BY id DESC
               ) AS rn
        FROM tax_documents
        WHERE status <> 'CANCELLED'
    ), removed AS (
        DELETE FROM tax_documents
        WHERE status <> 'CANCELLED'
          AND id IN (SELECT id FROM ranked WHERE rn > 1)
        RETURNING 1
    )
    SELECT count(*) INTO removed_count FROM removed;

    IF removed_count > 0 THEN
        RAISE NOTICE 'uk_tax_documents_sale_active: removed % duplicate non-voided tax_documents row(s) (kept the latest per sale)', removed_count;
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_tax_documents_sale_active
    ON tax_documents(sale_id)
    WHERE status <> 'CANCELLED';
