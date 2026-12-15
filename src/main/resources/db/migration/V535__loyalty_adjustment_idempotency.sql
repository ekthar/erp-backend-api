-- Loyalty adjustments need an idempotency key so client retries of the same adjustment
-- request do not double-apply points/amount. loyalty_transactions carries no organization_id
-- of its own (it is scoped through loyalty_accounts -> customers -> parties), so uniqueness is
-- enforced per loyalty account — each account belongs to exactly one organization, which makes
-- (account, key) equivalent to (organization, key) for this table. NULL keys are unaffected
-- because Postgres treats NULLs as distinct in unique indexes.
ALTER TABLE loyalty_transactions
    ADD COLUMN idempotency_key VARCHAR(100);

CREATE UNIQUE INDEX uk_loyalty_transactions_account_idempotency
    ON loyalty_transactions (loyalty_account_id, idempotency_key)
    WHERE idempotency_key IS NOT NULL;
