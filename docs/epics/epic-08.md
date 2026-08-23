# Epic 8 — Pricing and Promotions

## 1. Overview

Epic 8 calculates selling prices from price lists, customer groups, quantity tiers, and promotions. It provides a reusable pricing endpoint rather than putting discount arithmetic inside a controller or POS client. `PricingService` resolves applicable prices, evaluates promotion rules and rewards, applies configured stacking behavior, rounds money, and returns a calculation response.

The present API is a calculation/preview contract. It is not a durable checkout quote. The current sale DTO and `SaleService` validate the current backend price through `SalePriceRepository`, but they do not persist a PricingService quote ID, promotion snapshot, coupon snapshot, or free-line record. That distinction is critical for financial history.

## 2. Beginner explanation

A price list is a collection of prices for products/units. A customer group can select a list or discount behavior. A quantity tier can change the unit price when enough quantity is requested. A promotion adds a conditional reward such as a percentage discount, fixed discount, or BOGO/free quantity. The calculator reads the request, chooses eligible configuration, and returns amounts and trace information.

The service does not itself make a sale. It provides a preview that another workflow may use. Because price and promotion configuration can change, a completed financial document should store the values it actually used. That sale snapshot layer is not present in the current sale API.

## 3. Architecture

```mermaid
flowchart LR
    Client --> Security[JWT and authority]
    Security --> PricingController[PricingController]
    Security --> PromotionController[PromotionController]
    PricingController --> PricingService[PricingService]
    PromotionController --> PromotionService[PromotionService]
    PricingService --> PricingRepo[PricingRepository]
    PricingService --> PromotionRepo[PromotionRepository]
    PricingService --> CouponRepo[CouponRepository when coupon supplied]
    PricingService --> DB[(PostgreSQL through jOOQ adapters)]
    Sale[Epic 5 sale] --> SalePriceRepo[SalePriceRepository]
```

## 4. Files and routes

| File | Responsibility |
|---|---|
| `pricing/application/dto/PricingDto.java` | Price-list, item, calculation request/response records. |
| `pricing/application/dto/PromotionDto.java` | Promotion, rule, reward request/response records. |
| `pricing/application/service/PricingService.java` | Price resolution, rule matching, reward calculation, rounding, and response mapping. |
| `pricing/application/service/PromotionService.java` | Promotion configuration lifecycle. |
| `pricing/domain/model/PricingModels.java` | Price list and item domain records. |
| `pricing/domain/model/PromotionModels.java` | Promotion, rule, and reward records. |
| `pricing/domain/repository/PricingRepository.java` | Price persistence and product classification port. |
| `pricing/domain/repository/PromotionRepository.java` | Promotion persistence and atomic redemption reservation. |
| `pricing/infrastructure/persistence/jooq/JooqPricingRepository.java` | Price SQL and mapping. |
| `pricing/infrastructure/persistence/jooq/JooqPromotionRepository.java` | Promotion SQL, JSONB rule/reward mapping, and usage update. |
| `pricing/presentation/rest/PricingController.java` | Price-list and calculation routes. |
| `pricing/presentation/rest/PromotionController.java` | Promotion CRUD routes. |

Routes are `POST/GET/PUT /api/v1/pricing/price-lists`, item routes under `/price-lists/{id}/items`, `POST /api/v1/pricing/calculate`, and `POST/GET/PUT /api/v1/promotions` with `/{id}` variants.

## 5. Execution flow

`PricingController` binds `CalculateRequest` and calls `PricingService`. The service resolves organization context, checks request lines, resolves applicable price-list values using store/customer-group/product/unit/quantity context, and evaluates active promotions in validity order and priority. A coupon code, when supplied, is validated against the coupon repository without consuming it. Rules match product/category/brand/quantity/minimum-cart conditions supported by the current request model. Rewards calculate percentage, fixed, or free-quantity effects. The service applies the configured selection/stacking behavior, caps or rounds according to its rules, maps each line and total, and returns trace values.

`PromotionService` owns configuration writes. It validates dates, rule/reward shape, priority/exclusivity settings, creates or updates the promotion through the repository, and maps domain models to responses. `JooqPromotionRepository` stores structured rules/rewards using the database JSON representation and performs tenant-scoped lookup. `reserveRedemption` increments usage only when no usage limit exists or the current count is below that limit; zero updated rows means capacity is exhausted.

## 6. Data and behavior details

`PricingDto.CalculateRequest` contains customer/store context, lines, and optional coupon code. `CalculateResponse` contains calculated totals, line results, price-list information, and trace information. It does not contain a durable quote identifier or a complete promotion snapshot. `PromotionDto` represents rules and rewards, but the current model does not define a deterministic bundle definition.

The code supports category and brand matching through tenant-scoped product classification, quantity and minimum-cart conditions, and percentage/fixed/BOGO-style rewards according to the current service. Unsupported bundle semantics are rejected rather than silently guessed. Full sale completion usage consumption and free-line persistence are not implemented by this module.

## 7. Libraries, database, and security

Spring MVC, Security, Validation, transactions, jOOQ, Jackson/JSONB mapping, PostgreSQL, and Flyway are used. `V60__harden_pricing_promotions.sql`, `V61__seed_pricing_promotions_permissions.sql`, and `V71__add_promotion_brand_rules.sql` are the principal migrations. Money is represented with `BigDecimal` and the pricing service applies two-decimal half-up rounding where defined.

All reads/writes resolve organization context and use tenant predicates. Controllers enforce authorities. Configuration changes are mutable, so downstream financial workflows must snapshot the applied result.

## 8. Errors and edge cases

Known failures include missing context, missing price list/item, invalid date range, duplicate code, invalid rule/reward shape, invalid coupon, inactive/expired promotion, no applicable price, usage limit exhausted, and version conflict. The promotion/pricing handlers map known errors to structured responses.

Important cases include multiple eligible promotions, an exclusive higher-priority rule, best-only selection, stack behavior, minimum-cart boundary, quantity-tier boundary, category/brand mismatch, expired coupon, and a repeated redemption request. The preview does not consume usage; coupon redemption must occur transactionally in a completed sale workflow. The current system does not provide a durable quote to protect a long-lived draft from all later configuration changes.

## 9. Tests and modification guide

`PricingServiceTest` covers arithmetic, price resolution, tax/discount-related calculations, promotion rules, rounding, and invalid configurations. `PromotionServiceTest` covers promotion configuration behavior. Coupon tests cover reservation through the coupon redemption service. The current suite lacks full cross-product/promotion combination coverage, MockMvc authorization coverage, concurrent database pricing/redemption tests, and sale-line snapshot integration.

To add a price rule, update the request/domain model, service evaluation, repository data shape if necessary, and tests at the boundary. Add a Flyway migration for schema changes. Do not make the POS client the pricing authority. If a promotion affects a completed sale, add a durable sale snapshot and idempotent consumption path rather than relying only on a preview response.

## 10. Summaries

For beginners: the pricing module calculates what an item should cost now; it is not yet the historical record of what a completed sale used. Price lists and promotions are configuration, while a sale snapshot must be immutable.

For developers: Epic 8 is a tenant-scoped Spring/jOOQ calculation and configuration module with BigDecimal rounding, classification-aware rule matching, coupon validation, priority/stack semantics, JSONB persistence, and atomic usage reservation. Quote persistence, free-line modeling, bundles, and complete sale-completion integration remain open.

## References

[1]: ../../src/main/java/com/jvjhs/erp/pricing/application/service/PricingService.java
[2]: ../../src/main/java/com/jvjhs/erp/pricing/application/service/PromotionService.java
[3]: ../../src/main/java/com/jvjhs/erp/pricing/application/dto/PricingDto.java
[4]: ../../src/main/java/com/jvjhs/erp/pricing/infrastructure/persistence/jooq/JooqPromotionRepository.java
[5]: ../../src/main/resources/db/migration/V60__harden_pricing_promotions.sql
[6]: ../../src/test/java/com/jvjhs/erp/pricing/application/service/PricingServiceTest.java
