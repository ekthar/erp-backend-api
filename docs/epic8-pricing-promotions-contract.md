# Epic 8 — Pricing & Promotions Contract

Epic 8 provides organization-scoped price-list and promotion persistence plus a reusable pricing calculation endpoint. Price-list, promotion, and calculation routes are protected by the seeded `price-lists:*`, `pricing:calculate`, and `promotions:*` permissions.

Price lookup supports store-specific lists and customer-group lists, quantity tiers, and the existing customer-group discount seam. Organization-wide price-list rows remain valid for the authoritative Epic 5 sale-price lookup. Prices and discounts use `BigDecimal`; monetary results are rounded to two decimal places using half-up rounding. Tax calculation remains an Epic 9 responsibility.

Promotion definitions are persisted with validity, priority, exclusivity, stacking, and usage-limit fields. The current calculation service evaluates only the implemented percentage and fixed reward forms from active promotions. Other stored rule types and advanced semantics such as BOGO, bundle, minimum-cart, quantity-rule evaluation, coupon redemption, usage consumption, stacking enforcement, and sale-completion integration are not claimed as complete; callers must not infer those behaviors from the schema alone.

`POST /api/v1/pricing/calculate` returns the selected price, tier, customer-group discount, line totals, and calculation trace. `POST/GET/PUT /api/v1/pricing/price-lists` and their `/items` routes maintain price data. `POST/GET/PUT /api/v1/promotions` maintains promotion definitions and child rules/rewards.

The calculation request contains a coupon-code field for forward compatibility, but the current service does not redeem or apply coupons. Epic 5 sale completion remains the authoritative financial workflow and has not been silently modified by Epic 8. A future completion must snapshot the applied price, promotion, coupon, tax basis, payment coverage, return basis, and accounting amounts rather than re-reading mutable configuration.
