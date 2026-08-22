# Epic 8 — Pricing & Promotions Contract

Epic 8 provides store price lists, product/variant/unit quantity pricing, customer-group pricing, promotion definitions, and a reusable pricing calculation endpoint. All operations are organization-scoped and authorized with the seeded `price-lists:*`, `pricing:calculate`, and `promotions:*` permissions.

Price lookup uses store price list first, then the customer-group price list, with the Epic 7 group discount applied after price selection. Quantity pricing chooses the highest applicable minimum quantity. Prices and discounts use `BigDecimal`; money is rounded to two decimal places using half-up rounding. Price lists may be tax-inclusive or tax-exclusive; tax calculation remains an Epic 9 responsibility.

Promotion rules and rewards are persisted as explicit child records with validity, numeric priority, exclusivity, stacking mode, and usage-limit fields. Lower numeric priority wins. An exclusive promotion blocks other promotions. Validity is start-inclusive and end-exclusive. The initial implementation accepts percentage, fixed, product/category/brand, BOGO, bundle, minimum-cart, and quantity rule types; unsupported rule semantics are rejected rather than inferred.

`POST /api/v1/pricing/calculate` returns the selected price, tier, customer-group discount, line totals, and a calculation trace. `POST/GET/PUT /api/v1/pricing/price-lists` and their `/items` routes maintain price data. `POST/GET/PUT /api/v1/promotions` maintains promotion definitions and child rules/rewards.

Coupon application is represented in the pricing request contract and remains compatible with the Epic 7 redemption seam. Sale completion must use the pricing result consistently for totals, tax basis, payment coverage, returns, and accounting snapshots; no completed financial document is mutated destructively.
