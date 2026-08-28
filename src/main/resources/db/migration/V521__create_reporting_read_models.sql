-- =====================================================================================
-- EPIC-F (FEAT-F-002): Reporting read-model foundation.
--
-- Introduces reporting-OWNED, event-fed materialized read models so the reporting read
-- path can stop cross-reading operational tables (sales/payments/inventory/tax_documents).
-- Projectors consume the transactional outbox event PAYLOAD (never operational tables) and
-- upsert into these tables by natural key, so at-least-once redelivery and cursor-based
-- replay reconstruct the read models idempotently.
--
-- DERIVED / REBUILDABLE PROJECTIONS: these tables are NOT systems of record. They are
-- rebuildable projections of the outbox event history. They therefore carry only
-- created_at/updated_at bookkeeping columns and INTENTIONALLY OMIT the full audit/version
-- baseline (created_by/updated_by/version/optimistic-locking) that operational tables carry:
-- there is nothing to optimistically lock or audit-trail on a projection that can be dropped
-- and rebuilt from events at any time.
--
-- MERGE ORDER: this migration is authored for the documented epic merge order
-- 0 < A < B < C < D < E < F. The corrected base ends at V517 (offline-sync/reporting
-- foundation), and V518 (EPIC-D) plus V519/V520 (EPIC-E) are reserved on their respective
-- branches that merge before F, so EPIC-F takes V521 to avoid a Flyway version collision
-- when the branches are integrated in that order.
--
-- Feed status per table (this base emits ONLY SALE_COMPLETED today):
--   * reporting_daily_sales_summary       -> fed by SALE_COMPLETED now.
--   * reporting_sales_by_product          -> fed by SALE_COMPLETED line items now.
--   * reporting_tax_summary               -> taxable/tax fed by SALE_COMPLETED now;
--                                            document_count extendable via tax-document events later.
--   * reporting_payment_method_breakdown  -> ACTIVATES on EPIC-D PaymentCaptured/PaymentRefunded
--                                            merge; projector skeleton exists but is inert on this base.
--   * reporting_inventory_valuation_snapshot -> ACTIVATES on EPIC-D inventory movement events merge;
--                                            projector skeleton exists but is inert on this base.
--   * reporting_projection_cursor         -> per-org, per-projection outbox cursor that makes
--                                            replay/backfill idempotent and resumable.
--
-- STORE-SCOPE INVARIANT (store_id nullability): store_id is declared nullable so these tables
-- can also hold org-level (store-agnostic) rollups later. However, the natural-key UNIQUE
-- constraints and the accumulating ON CONFLICT upserts REQUIRE a NON-NULL store_id to dedupe
-- correctly: PostgreSQL treats NULLs as DISTINCT in a UNIQUE index, so a row with store_id NULL
-- would never match an existing row via ON CONFLICT and would insert a duplicate instead of
-- accumulating, defeating idempotency. This is SAFE ON THIS BASE because the only active feed is
-- SALE_COMPLETED and sales.store_id is NOT NULL, so every projected row carries a concrete store.
-- DEFERRED EPIC-D CONCERN: before the payment/inventory projectors go live, either (a) guarantee
-- their events always carry a store, or (b) switch these UNIQUE keys to NULLS NOT DISTINCT (PG 15+)
-- or use a sentinel store id for org-level rollups. Do not rely on NULL store_id accumulating.
-- =====================================================================================

-- Daily sales summary (one row per org/store/business_date/currency), fed by SALE_COMPLETED.
CREATE TABLE reporting_daily_sales_summary (
    id              BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations (id),
    store_id        BIGINT REFERENCES stores (id),
    business_date   DATE NOT NULL,
    sale_count      BIGINT NOT NULL DEFAULT 0,
    gross_amount    NUMERIC(18, 2) NOT NULL DEFAULT 0,
    discount_amount NUMERIC(18, 2) NOT NULL DEFAULT 0,
    tax_amount      NUMERIC(18, 2) NOT NULL DEFAULT 0,
    net_amount      NUMERIC(18, 2) NOT NULL DEFAULT 0,
    currency        VARCHAR(3) NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reporting_daily_sales UNIQUE (organization_id, store_id, business_date, currency)
);
CREATE INDEX idx_reporting_daily_sales_org_date
    ON reporting_daily_sales_summary (organization_id, business_date);

-- Sales aggregated per product (one row per org/store/business_date/product/unit), fed by SALE_COMPLETED lines.
CREATE TABLE reporting_sales_by_product (
    id              BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations (id),
    store_id        BIGINT REFERENCES stores (id),
    business_date   DATE NOT NULL,
    product_id      BIGINT NOT NULL,
    product_unit_id BIGINT,
    quantity        NUMERIC(18, 3) NOT NULL DEFAULT 0,
    net_amount      NUMERIC(18, 2) NOT NULL DEFAULT 0,
    tax_amount      NUMERIC(18, 2) NOT NULL DEFAULT 0,
    cost_amount     NUMERIC(18, 2) NOT NULL DEFAULT 0,
    margin_amount   NUMERIC(18, 2) NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reporting_sales_by_product
        UNIQUE (organization_id, store_id, business_date, product_id, product_unit_id)
);
CREATE INDEX idx_reporting_sales_by_product_org_date
    ON reporting_sales_by_product (organization_id, business_date);

-- Payment-method breakdown (one row per org/store/business_date/payment_method).
-- Structured for EPIC-D PaymentCaptured/PaymentRefunded; the projector skeleton exists now
-- but stays inert until those event types are emitted (do NOT wire against a not-present event).
CREATE TABLE reporting_payment_method_breakdown (
    id                BIGSERIAL PRIMARY KEY,
    organization_id   BIGINT NOT NULL REFERENCES organizations (id),
    store_id          BIGINT REFERENCES stores (id),
    business_date     DATE NOT NULL,
    payment_method    VARCHAR(64) NOT NULL,
    transaction_count BIGINT NOT NULL DEFAULT 0,
    amount            NUMERIC(18, 2) NOT NULL DEFAULT 0,
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reporting_payment_method
        UNIQUE (organization_id, store_id, business_date, payment_method)
);
CREATE INDEX idx_reporting_payment_method_org_date
    ON reporting_payment_method_breakdown (organization_id, business_date);

-- Tax summary (one row per org/store/business_date). Taxable/tax fed by SALE_COMPLETED now;
-- document_count is left extendable for tax-document events once they are emitted.
CREATE TABLE reporting_tax_summary (
    id              BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations (id),
    store_id        BIGINT REFERENCES stores (id),
    business_date   DATE NOT NULL,
    taxable_amount  NUMERIC(18, 2) NOT NULL DEFAULT 0,
    tax_amount      NUMERIC(18, 2) NOT NULL DEFAULT 0,
    document_count  BIGINT NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reporting_tax_summary UNIQUE (organization_id, store_id, business_date)
);
CREATE INDEX idx_reporting_tax_summary_org_date
    ON reporting_tax_summary (organization_id, business_date);

-- Inventory valuation movement feed (one row per org/store/business_date/product).
-- Structured for EPIC-D InventoryAdjusted/InventoryTransferred/PurchaseReceived; the projector
-- skeleton exists now but stays inert until those event types are emitted.
CREATE TABLE reporting_inventory_valuation_snapshot (
    id              BIGSERIAL PRIMARY KEY,
    organization_id BIGINT NOT NULL REFERENCES organizations (id),
    store_id        BIGINT REFERENCES stores (id),
    business_date   DATE NOT NULL,
    product_id      BIGINT NOT NULL,
    quantity_delta  NUMERIC(18, 3) NOT NULL DEFAULT 0,
    valuation_delta NUMERIC(18, 2) NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reporting_inventory_valuation
        UNIQUE (organization_id, store_id, business_date, product_id)
);
CREATE INDEX idx_reporting_inventory_valuation_org_date
    ON reporting_inventory_valuation_snapshot (organization_id, business_date);

-- Per-org, per-projection outbox cursor: the last outbox_events.id applied by a projection.
-- Resetting a cursor (and optionally truncating target rows) lets the rebuild path replay the
-- outbox history idempotently, since the projectors accumulate by natural key.
CREATE TABLE reporting_projection_cursor (
    id                    BIGSERIAL PRIMARY KEY,
    organization_id       BIGINT NOT NULL REFERENCES organizations (id),
    projection_name       VARCHAR(128) NOT NULL,
    last_outbox_event_id  BIGINT NOT NULL DEFAULT 0,
    updated_at            TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_reporting_projection_cursor UNIQUE (organization_id, projection_name)
);

-- Reuses the existing reports:read permission (seeded in V510) for both read and rebuild.
-- No new permission is introduced: the rebuild path is an org-scoped reporting-admin action
-- that stays within the same read-reporting scope, so a distinct scope is not warranted here.
