ALTER TABLE inventory_movements
    ADD COLUMN reversal_of_movement_id BIGINT;

ALTER TABLE inventory_movements
    ADD CONSTRAINT fk_inventory_movements_reversal_of
        FOREIGN KEY (reversal_of_movement_id)
        REFERENCES inventory_movements (id);

ALTER TABLE inventory_movements
    ADD CONSTRAINT chk_inventory_movements_not_self_reversal
        CHECK (
            reversal_of_movement_id IS NULL
            OR reversal_of_movement_id <> id
        );

CREATE UNIQUE INDEX uk_inventory_movements_one_reversal
    ON inventory_movements (reversal_of_movement_id)
    WHERE reversal_of_movement_id IS NOT NULL;

CREATE INDEX idx_inventory_movements_reversal_of
    ON inventory_movements (reversal_of_movement_id)
    WHERE reversal_of_movement_id IS NOT NULL;

