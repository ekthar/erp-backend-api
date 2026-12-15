-- =============================================================================
-- V554: Register shift naming + back-office day-close workflow
-- =============================================================================
-- 1. Named counter shifts: a session may carry the shift label it belongs to
--    (e.g. 'MORNING', 'EVENING'). NULL for legacy sessions / unnamed shifts.
-- 2. Day-close verification lifecycle, orthogonal to the POS session status:
--       PENDING_VERIFICATION -> VERIFIED -> CLOSED
--    A closed POS session starts at PENDING_VERIFICATION; a back-office user
--    verifies it (day_close_verified_by/at) and finally posts the cash variance
--    to the ledger, which closes the day (day_close_status = CLOSED) and stores
--    the resulting journal entry id plus the optional employee the variance was
--    charged to.
-- 3. Backfill: sessions that already have a physical closing count are historical
--    days that were reconciled offline; they are marked CLOSED so they never
--    enter the verification queue.
-- =============================================================================

ALTER TABLE register_sessions ADD COLUMN IF NOT EXISTS shift_name VARCHAR(40);

ALTER TABLE register_sessions
    ADD COLUMN IF NOT EXISTS day_close_status VARCHAR(24) NOT NULL DEFAULT 'PENDING_VERIFICATION';

ALTER TABLE register_sessions
    ADD CONSTRAINT chk_register_sessions_day_close_status
    CHECK (day_close_status IN ('PENDING_VERIFICATION', 'VERIFIED', 'CLOSED'))
    NOT VALID;

ALTER TABLE register_sessions ADD COLUMN IF NOT EXISTS day_close_verified_by BIGINT;
ALTER TABLE register_sessions ADD COLUMN IF NOT EXISTS day_close_verified_at TIMESTAMP WITH TIME ZONE;
ALTER TABLE register_sessions ADD COLUMN IF NOT EXISTS variance_posted_journal_id BIGINT;
ALTER TABLE register_sessions ADD COLUMN IF NOT EXISTS variance_posted_to_employee_id BIGINT;

-- Backfill: any session that already has a physical closing count was fully
-- reconciled before this workflow existed.
UPDATE register_sessions
SET day_close_status = 'CLOSED'
WHERE closing_cash IS NOT NULL
  AND day_close_status = 'PENDING_VERIFICATION';

-- Shift/day lookups are always register-scoped (register_sessions carries no
-- organization_id; organization scoping resolves through the registers join),
-- so the composite index follows the same shape as the queries.
CREATE INDEX IF NOT EXISTS idx_register_sessions_register_business_date
    ON register_sessions(register_id, business_date);

-- =============================================================================
-- Counter Shift Report read model (consumed by the EPIC-G report engine via
-- CounterShiftReportProvider, report key 'counter_shift').
--
-- One row per register session, computed from the real source tables:
--   payments / payment_methods  -> cash / card / UPI tender breakdown
--   sale_coupon_redemptions     -> coupon discounts (status REDEEMED)
--   loyalty_transactions        -> loyalty redemptions (type REDEEM)
--   sales (sale_type = 'CREDIT')-> credit sales
--   sale_returns / lines        -> sales return amounts
--   refunds                     -> refunds (all methods; cash leg separated)
--
-- Documented 0-mapped concepts (no backing data yet):
--   sr_adjusted_amount    - no sale-return-to-inventory adjustment concept exists
--   prepaid_coupon_amount - no prepaid-coupon-sale concept exists
--   adjust_amount         - no manual cash drawer adjustment concept exists
-- =============================================================================

CREATE OR REPLACE VIEW reporting_counter_shift AS
SELECT
    rs.id                                                        AS session_id,
    r.organization_id                                            AS organization_id,
    r.store_id                                                   AS store_id,
    rs.register_id                                               AS register_id,
    rs.business_date                                             AS business_date,
    rs.shift_name                                                AS shift_name,
    rs.status                                                    AS session_status,
    rs.day_close_status                                          AS day_close_status,
    rs.opened_by                                                 AS opened_by,
    u.username                                                   AS opened_by_name,
    rs.opened_at                                                 AS opened_at,
    rs.closed_at                                                 AS closed_at,
    -- Physical count at open is the only opening figure captured; system and
    -- physical opening cash are indistinguishable today (documented assumption).
    COALESCE(rs.opening_cash, 0)                                 AS opening_physical_cash,
    COALESCE(rs.opening_cash, 0)                                 AS opening_system_cash,
    cash_in.cash_sale_amount                                     AS cash_sale_amount,
    card_in.card_sale_amount                                     AS card_sale_amount,
    upi_in.upi_amount                                            AS upi_amount,
    COALESCE(card_in.card_sale_amount, 0) - COALESCE(card_refund.card_refund_amount, 0)
                                                                 AS card_amount,
    coupon.coupon_amount                                         AS coupon_amount,
    redeem.redeem_amount                                         AS redeem_amount,
    credit.credit_amount                                         AS credit_amount,
    returns.sales_return_amount                                  AS sales_return_amount,
    CAST(0 AS numeric(18, 2))                                    AS sr_adjusted_amount,
    refund.refund_amount                                         AS refund_amount,
    CAST(0 AS numeric(18, 2))                                    AS prepaid_coupon_amount,
    CAST(0 AS numeric(18, 2))                                    AS adjust_amount,
    COALESCE(rs.opening_cash, 0)
        + COALESCE(cash_in.cash_sale_amount, 0)
        - COALESCE(cash_refund.cash_refund_amount, 0)            AS cash_balance,
    rs.closing_cash                                              AS closing_physical_cash,
    rs.expected_cash                                             AS closing_system_cash,
    COALESCE(cash_in.cash_sale_amount, 0)
        + COALESCE(card_in.card_sale_amount, 0)
        + COALESCE(upi_in.upi_amount, 0)
        + COALESCE(credit.credit_amount, 0)
        + COALESCE(coupon.coupon_amount, 0)
        + COALESCE(redeem.redeem_amount, 0)
        - COALESCE(returns.sales_return_amount, 0)
        - COALESCE(refund.refund_amount, 0)                      AS grand_total
FROM register_sessions rs
JOIN registers r ON r.id = rs.register_id
LEFT JOIN users u ON u.id = rs.opened_by
LEFT JOIN LATERAL (
    SELECT SUM(p.amount) AS cash_sale_amount
    FROM payments p
    JOIN sales s ON s.id = p.sale_id
    JOIN payment_methods pm ON pm.id = p.payment_method_id
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND UPPER(pm.method_type) = 'CASH'
      AND p.status IN ('COMPLETED', 'PARTIALLY_REFUNDED', 'REFUNDED')
) cash_in ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(p.amount) AS card_sale_amount
    FROM payments p
    JOIN sales s ON s.id = p.sale_id
    JOIN payment_methods pm ON pm.id = p.payment_method_id
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND UPPER(pm.method_type) IN ('CARD', 'CREDIT_CARD', 'DEBIT_CARD')
      AND p.status IN ('COMPLETED', 'PARTIALLY_REFUNDED', 'REFUNDED')
) card_in ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(p.amount) AS upi_amount
    FROM payments p
    JOIN sales s ON s.id = p.sale_id
    JOIN payment_methods pm ON pm.id = p.payment_method_id
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND UPPER(pm.method_type) = 'UPI'
      AND p.status IN ('COMPLETED', 'PARTIALLY_REFUNDED', 'REFUNDED')
) upi_in ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(cr.discount_amount) AS coupon_amount
    FROM sale_coupon_redemptions cr
    JOIN sales s ON s.id = cr.sale_id
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND cr.status = 'REDEEMED'
) coupon ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(lt.amount) AS redeem_amount
    FROM loyalty_transactions lt
    JOIN sales s ON s.id = lt.sale_id
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND UPPER(lt.transaction_type) = 'REDEEM'
) redeem ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(s.grand_total) AS credit_amount
    FROM sales s
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND UPPER(s.sale_type) = 'CREDIT'
) credit ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(srl.refund_amount) AS sales_return_amount
    FROM sale_returns sr
    JOIN sale_return_lines srl ON srl.sale_return_id = sr.id
    JOIN sales s ON s.id = sr.sale_id
    WHERE s.register_session_id = rs.id
      AND sr.status = 'COMPLETED'
) returns ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(rf.amount) AS refund_amount
    FROM refunds rf
    JOIN sales s ON s.id = rf.sale_id
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND rf.status IN ('APPROVED', 'PROCESSING', 'PROCESSED')
) refund ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(rf.amount) AS card_refund_amount
    FROM refunds rf
    JOIN sales s ON s.id = rf.sale_id
    JOIN payments p ON p.id = rf.payment_id
    JOIN payment_methods pm ON pm.id = p.payment_method_id
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND UPPER(pm.method_type) IN ('CARD', 'CREDIT_CARD', 'DEBIT_CARD')
      AND rf.status IN ('APPROVED', 'PROCESSING', 'PROCESSED')
) card_refund ON TRUE
LEFT JOIN LATERAL (
    SELECT SUM(rf.amount) AS cash_refund_amount
    FROM refunds rf
    JOIN sales s ON s.id = rf.sale_id
    JOIN payments p ON p.id = rf.payment_id
    JOIN payment_methods pm ON pm.id = p.payment_method_id
    WHERE s.register_session_id = rs.id
      AND s.status <> 'VOIDED'
      AND UPPER(pm.method_type) = 'CASH'
      AND rf.status IN ('APPROVED', 'PROCESSING', 'PROCESSED')
) cash_refund ON TRUE;
