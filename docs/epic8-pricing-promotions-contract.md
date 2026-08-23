# Epic 8 — Pricing & Promotions Contract

Epic 8 provides organization-scoped price-list and promotion persistence plus a reusable pricing calculation endpoint. Price-list, promotion, and calculation routes are protected by the seeded `price-lists:*`, `pricing:calculate`, and `promotions:*` permissions.

Price-list creation supports both store-specific lists and organization-wide lists (`storeId: null`). Pricing lookup gives precedence to a matching store list, then a customer-group list, then an organization-wide list. Quantity tiers, customer-group discounts, and active percentage/fixed promotions are calculated with `BigDecimal`; monetary results are rounded to two decimal places using half-up rounding. Tax calculation remains an Epic 9 responsibility.

The promotion configuration service rejects rule types and reward forms that the current calculation engine cannot evaluate. The supported constrained set is product/minimum-quantity matching with percentage or fixed-amount rewards. BOGO, bundle, category/brand, minimum-cart, free-quantity, and other unsupported semantics are rejected rather than silently saved and misapplied. Active promotions are ordered by priority, but usage redemption and full stacking/exclusivity lifecycle behavior are not yet integrated with sale completion.

`POST /api/v1/pricing/calculate` returns the selected price, tier, customer-group discount, line totals, and a calculation trace. `POST/GET/PUT /api/v1/pricing/price-lists` and their `/items` routes maintain price data. `POST/GET/PUT /api/v1/promotions` maintains promotion definitions and child rules/rewards.

The calculation request contains a coupon-code field for forward compatibility. A non-empty coupon code is rejected explicitly because coupon redemption, usage consumption, and sale-completion integration remain Epic 7/Epic 5 workflow responsibilities. Applied prices and discounts must be snapshotted by any future financial document workflow; mutable pricing configuration must not be re-read for historical documents.
