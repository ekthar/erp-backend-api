-- Payments hardening:
-- 1. Client-supplied idempotency key for createPayment. When present, repeat requests with the
--    same (organization_id, idempotency_key) return the original payment instead of inserting a
--    duplicate. The partial unique index is the authoritative concurrency backstop; NULL keys
--    (payments created without a client key) are unaffected because Postgres treats NULLs as
--    distinct in unique indexes.
-- 2. Optimistic-lock version column so updatePayment can reject lost updates the way every
--    other versioned aggregate in the platform does (expectedVersion guard on UPDATE).
ALTER TABLE payments
    ADD COLUMN idempotency_key VARCHAR(100),
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

CREATE UNIQUE INDEX uk_payments_org_idempotency_key
    ON payments (organization_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
