-- Price lists need to declare whether their unit prices already contain GST (and cess).
-- When tax_inclusive is TRUE the sale calculator extracts the tax from the gross unit price
-- via GstCalculator.calculateLine instead of stacking GST on top, so GST-inclusive price
-- lists are not double-taxed. Defaults to FALSE (tax-exclusive), the historical behavior.
-- V60 already added tax_inclusive to price_lists; IF NOT EXISTS keeps fresh-DB Flyway runs
-- (V60 -> V533 in order) and in-place upgrades both green.
ALTER TABLE price_lists
    ADD COLUMN IF NOT EXISTS tax_inclusive BOOLEAN DEFAULT FALSE;
