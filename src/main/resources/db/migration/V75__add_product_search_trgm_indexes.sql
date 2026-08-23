-- F-03.1 Product search performance.
-- The list endpoint filters on lower(sku) / lower(name) with substring patterns,
-- which a plain B-tree index cannot serve. A GIN trigram index supports LIKE '%..%'
-- for these expressions.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX idx_products_org_sku_trgm
    ON products USING gin (lower(sku) gin_trgm_ops);

CREATE INDEX idx_products_org_name_trgm
    ON products USING gin (lower(name) gin_trgm_ops);