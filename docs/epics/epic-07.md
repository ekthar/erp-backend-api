# Epic 7 — Customers, Loyalty, and Coupons

## 1. Overview

Epic 7 manages the customer information used by sales, customer groups used by pricing, loyalty accounts and point transactions, and coupons that can be validated and redeemed. The modules are separate because customer identity, loyalty accounting, and promotion redemption have different lifecycle and integrity rules.

The current implementation is tenant-scoped and has application services, repository ports, jOOQ adapters, DTOs, controllers, and module error handlers. Coupon redemption is idempotent per coupon/sale boundary and linked promotion capacity is reserved atomically. The current sale DTO/service does not yet invoke coupon redemption during sale completion; that remains a cross-Epic integration gap.

## 2. Beginner explanation

A customer is a person or business record. A customer group is a classification that pricing can use. A loyalty account holds points for a customer, while a loyalty transaction explains why points changed. A coupon is a code with validity and usage rules. Validation checks whether it may be used; redemption records that it was used. These are not interchangeable operations: a preview or validation must not consume a coupon.

The service obtains the organization from the authenticated request rather than trusting a client organization ID. It validates related customer and promotion records, persists through a repository, and returns DTOs. PostgreSQL constraints and transactions are the final protection against duplicate or cross-tenant data.

## 3. Architecture

```mermaid
flowchart LR
    Client --> Security[JWT and permission checks]
    Security --> CustomerController[CustomerController]
    Security --> LoyaltyController[LoyaltyController]
    Security --> CouponController[CouponController]
    CustomerController --> CustomerService[CustomerService]
    LoyaltyController --> LoyaltyService[LoyaltyService]
    CouponController --> CouponService[CouponService]
    CustomerService --> CustomerRepo[jOOQ customer repository]
    LoyaltyService --> LoyaltyRepo[jOOQ loyalty repository]
    CouponService --> CouponRepo[jOOQ coupon repository]
    CouponService --> PromotionRepo[PromotionRepository]
    CustomerRepo --> DB[(PostgreSQL)]
    LoyaltyRepo --> DB
    CouponRepo --> DB
    PromotionRepo --> DB
```

## 4. Files and APIs

Customer files are `customer/application/dto/CustomerDto.java`, `CustomerService.java`, customer models, `CustomerRepository.java`, `JooqCustomerRepository.java`, `CustomerController.java`, and `CustomerExceptionHandler.java`. They expose `/api/v1/customers` create/read/list/update and activate/deactivate routes, nested address routes, and customer-group routes under `/groups`.

Loyalty files are `loyalty/application/dto/LoyaltyDto.java`, `LoyaltyService.java`, `LoyaltyAccount.java`, `LoyaltyTransaction.java`, `LoyaltyRepository.java`, `JooqLoyaltyRepository.java`, and `LoyaltyController.java`. The controller exposes `/api/v1/customers/{customerId}/loyalty`, `/adjustments`, and `/history` routes.

Coupon files are `coupon/application/dto/CouponDto.java`, `CouponService.java`, `Coupon.java`, `CouponRedemption.java`, `CouponRepository.java`, `JooqCouponRepository.java`, and `CouponController.java`. Routes include `POST/GET /api/v1/coupons`, `GET/PUT /api/v1/coupons/{id}`, `POST /api/v1/coupons/validate`, and `POST /api/v1/coupons/{code}/redeem`.

## 5. Core execution flows

Customer create validates required fields and group/reference constraints, normalizes values, checks organization-scoped uniqueness, persists the record, and writes an audit snapshot. Customer update uses an expected version. Address operations first verify the customer belongs to the organization. Group operations use the same tenant and version principles.

A loyalty account operation verifies the customer and account relationship, then creates or reads the account. An adjustment validates the point amount and records a transaction rather than silently overwriting a balance. History is read through a tenant-scoped repository query so the caller can see the reason and resulting point movement.

Coupon validation normalizes the code, checks the organization, active state and validity window, and checks linkage/eligibility conditions. Redemption requires a completed sale and uses the coupon repository to detect an existing redemption. A matching existing redemption is returned idempotently. For a linked promotion, `PromotionRepository.reserveRedemption(organizationId, promotionId)` performs an atomic counter update that succeeds only while the usage limit is not reached. The reservation and redemption occur in the same transaction; if redemption fails, the counter update rolls back. An unlinked coupon does not reserve promotion capacity.

## 6. Data and integrity

`V58__harden_customers_loyalty_coupons.sql` and `V59__seed_customer_loyalty_coupon_permissions.sql` establish the feature schema hardening and permissions. Customer, group, account, coupon, and redemption rows are organization-scoped. Promotion usage is part of Epic 8 but the reservation is called from coupon redemption, creating a deliberate cross-module repository dependency.

Customer and coupon monetary/usage fields must not be represented as floating point. The current DTOs and repositories use Java decimal/integer types according to their meaning. Loyalty points are recorded as transactions so a later audit can explain balance changes.

## 7. Libraries, errors, and security

Spring MVC, Spring Security, Jakarta Validation, Spring transactions, jOOQ, Jackson audit serialization, and PostgreSQL/Flyway are the main dependencies. Known errors include missing organization context, customer/group/coupon/account not found, duplicate records, invalid status, invalid validity dates, already redeemed, promotion usage exhausted, invalid point adjustment, and stale version. Module handlers map known errors to structured API responses.

JWT authentication and controller authorities protect routes. Service and repository methods carry organization IDs. A coupon code must not be used as a cross-tenant global lookup. Redemption idempotency keys and database uniqueness are important in the face of client retries.

## 8. Tests and gaps

`CustomerServiceTest`, `LoyaltyServiceTest`, and `CouponServiceTest` cover core service validation and mapping. Coupon tests cover completed-sale redemption behavior, idempotent replays, linked promotion capacity, and usage-limit denial. The full application context validates migrations. Missing coverage includes a complete MockMvc authority matrix, real PostgreSQL concurrent redemption race, full customer-address repository tenant tests, and the actual sale-completion integration that consumes a validated coupon.

## 9. How to modify

Change request fields in the relevant DTO, business rules in the service, and persistence in repository port/adapter pairs. A new loyalty balance-affecting operation should append a transaction. A new coupon redemption path must remain transactional and idempotent. If sale completion is extended, coordinate with Epic 5 without allowing a validation preview to consume usage. Add forward migrations for schema changes and integration tests for unique/locking behavior.

## 10. Beginner and technical summaries

Remember: customers provide identity, groups influence pricing, loyalty changes are explained by transactions, and coupons have separate validation and redemption operations. All are organization-scoped.

Technically, Epic 7 is a set of tenant-scoped Spring/jOOQ modules with optimistic lifecycle checks, audit hooks, idempotent coupon redemption, and atomic promotion-capacity reservation. Customer/loyalty/coupon local behavior is test-green, but sale completion integration and full enterprise endpoint/repository/concurrency coverage remain incomplete.

## References

[1]: ../../src/main/java/com/jvjhs/erp/customer/application/service/CustomerService.java
[2]: ../../src/main/java/com/jvjhs/erp/loyalty/application/service/LoyaltyService.java
[3]: ../../src/main/java/com/jvjhs/erp/coupon/application/service/CouponService.java
[4]: ../../src/main/java/com/jvjhs/erp/pricing/domain/repository/PromotionRepository.java
[5]: ../../src/main/resources/db/migration/V58__harden_customers_loyalty_coupons.sql
[6]: ../../src/test/java/com/jvjhs/erp/coupon/application/service/CouponServiceTest.java
