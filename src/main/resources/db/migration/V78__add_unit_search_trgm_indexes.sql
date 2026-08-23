-- F-03.3 Unit search performance.
-- The list endpoint filters on lower(code) / lower(name) with substring patterns,
-- which the B-tree indexes from V24 cannot serve. A GIN trigram index supports
-- LIKE '%..%' for these expressions.

CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX idx_units_org_code_trgm
    ON units USING gin (lower(code) gin_trgm_ops);

CREATE INDEX idx_units_org_name_trgm
    ON units USING gin (lower(name) gin_trgm_ops);
