ALTER TABLE inventory_balances
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE inventory_balances
    ADD CONSTRAINT chk_inventory_balances_version_non_negative
        CHECK (version >= 0);

ALTER TABLE inventory_movements
    DROP CONSTRAINT uk_inventory_movements_idempotency;

ALTER TABLE inventory_movements
    ADD CONSTRAINT uk_inventory_movements_org_idempotency
        UNIQUE (organization_id, idempotency_key);
