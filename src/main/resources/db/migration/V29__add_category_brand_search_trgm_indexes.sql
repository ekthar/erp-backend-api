-- F-03.2 Category and brand search performance.
-- The list endpoints filter on lower(code) / lower(name) with substring patterns,
-- which the B-tree indexes from V27 cannot serve. A GIN trigram index supports
-- LIKE '%..%' for these expressions.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX idx_product_categories_org_code_trgm
    ON product_categories USING gin (lower(code) gin_trgm_ops);

CREATE INDEX idx_product_categories_org_name_trgm
    ON product_categories USING gin (lower(name) gin_trgm_ops);

CREATE INDEX idx_brands_org_name_trgm
    ON brands USING gin (lower(name) gin_trgm_ops);