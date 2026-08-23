# Epic 8 — Pricing & Promotions Contract

Epic 8 provides tenant-scoped price lists, quantity tiers, customer-group discounts, active promotions, and a reusable pricing calculation endpoint. Store-specific, customer-group, and organization-wide price lists are resolved in deterministic precedence order, and monetary values use `BigDecimal` with two-decimal half-up rounding.

Promotion rules now support product, category, brand, quantity, and minimum-cart matching. Rewards support percentage, fixed amount, and BOGO/free-quantity discounts. Promotions are evaluated by priority; exclusive promotions stop lower-priority evaluation, `BEST_ONLY`/`CONFIGURABLE` selects the best eligible reward, and `STACK` adds eligible rewards before the discount cap. Category and brand matching uses tenant-scoped product classification. Unsupported bundle semantics remain rejected because the current request model does not contain a deterministic bundle definition.

A non-empty coupon code is validated against the tenant-scoped coupon repository and must be active, within its validity window, linked to an active promotion, and eligible for pricing preview. Usage consumption remains a sale-completion concern and must occur under an idempotent sale transaction; the pricing preview does not consume a coupon. The current branch does not silently ignore an invalid coupon.

The main routes are `POST /api/v1/pricing/calculate`, `POST/GET/PUT /api/v1/pricing/price-lists`, their `/items` routes, and `POST/GET/PUT /api/v1/promotions`. All routes require the existing backend permissions and organization context. Price and promotion configuration is mutable, so any financial document workflow must persist the calculated price, discount, promotion, and coupon values as historical snapshots.

Bundle definitions, full sale-completion coupon redemption, atomic promotion usage consumption, and sale-line promotion snapshot persistence require the sale integration boundary and remain separately tracked rather than being inferred from a preview response.
