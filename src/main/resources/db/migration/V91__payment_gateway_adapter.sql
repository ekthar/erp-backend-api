-- =============================================================================
-- V91: Payment gateway adapter support (EPIC-06 / F-06.4 - Razorpay)
-- =============================================================================
-- Gateway identifiers live primarily in payment_transactions (provider,
-- provider_transaction_id). refunds additionally stores the provider refund id
-- so webhook confirmations can be matched back to the originating refund.
-- =============================================================================

ALTER TABLE refunds ADD COLUMN IF NOT EXISTS gateway_refund_id VARCHAR(100);

CREATE INDEX IF NOT EXISTS idx_refunds_gateway_refund_id ON refunds(gateway_refund_id);

INSERT INTO permissions (code, module, description)
VALUES
    ('payments:gateway-order', 'PAYMENTS', 'Create gateway payment orders for a payment session')
ON CONFLICT (code) DO NOTHING;

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
CROSS JOIN permissions p
WHERE r.code = 'SUPERADMIN'
  AND p.code = 'payments:gateway-order'
ON CONFLICT (role_id, permission_id) DO NOTHING;