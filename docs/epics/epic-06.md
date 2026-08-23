# Epic 6 — Payments and Refunds

## 1. Overview

Epic 6 stores and manages payment methods, payment records, payment transactions, refunds, and refund authorization. It also supplies the payment-neutral `SalePaymentPort` used by Epic 5. The port allows sale completion to request method information and capture a settlement without coupling `SaleService` directly to payment tables.

This walkthrough documents the payment code that exists. The integrated production payment/refund path was an explicit boundary in the integration work; the repository does not prove a complete external gateway or end-to-end capture system.

## 2. Architecture

```mermaid
flowchart LR
    Client --> Security[JWT and authorities]
    Security --> Controllers[Payment and refund controllers]
    Controllers --> Services[Payment, transaction, and refund services]
    Services --> Ports[Payment repositories and RefundValidationPolicy]
    Ports --> Jooq[jOOQ adapters]
    Jooq --> DB[(PostgreSQL)]
    Sale[Epic 5 SaleService] --> Port[SalePaymentPort]
    Port --> Adapter[JooqSalePaymentPort]
    Adapter --> DB
```

The REST controllers bind DTOs and delegate. Services resolve organization context, validate amounts and states, call repository ports, write audit data where implemented, and map domain models. Repositories keep payment reads tenant-scoped. Refund validation calculates remaining refundable capacity before a refund is created or authorized.

## 3. Files and routes

| File/group | Responsibility |
|---|---|
| `payment/application/dto/PaymentDto.java` | Payment requests, responses, and page result. |
| `payment/application/dto/PaymentMethodDto.java` | Payment-method API records. |
| `payment/application/dto/PaymentRefundDto.java` | Refund requests, statuses, authorization, and refund calculations. |
| `payment/application/dto/PaymentTransactionDto.java` | Transaction request/response records. |
| `payment/application/service/PaymentService.java` | Payment lifecycle. |
| `payment/application/service/PaymentMethodService.java` | Payment-method lifecycle. |
| `payment/application/service/PaymentTransactionService.java` | Tenant-scoped transaction creation and lookup. |
| `payment/application/service/RefundService.java` | Refund lifecycle and authorization. |
| `payment/domain/model/*.java` | Payment, method, transaction, and refund models. |
| `payment/domain/repository/*.java` | Persistence ports, including sale amount lookup. |
| `payment/domain/validation/RefundValidationPolicy.java` | Remaining-balance and full/partial classification. |
| `payment/infrastructure/persistence/jooq/*.java` | PostgreSQL adapters. |
| `payment/presentation/rest/*Controller.java` | HTTP entry points. |
| `sale/application/service/SalePaymentPort.java` | Payment-neutral sale integration contract. |
| `sale/infrastructure/persistence/jooq/JooqSalePaymentPort.java` | Existing adapter for the sale boundary. |

Routes include `/api/v1/payments`, `/api/v1/payment-methods`, `/api/v1/payment-transactions`, and `/api/v1/refunds`. Controllers expose create/read/list/update/delete operations where present, refund authorization at `/api/v1/refunds/{id}/authorize`, and payment/sale lookup routes shown in the controller source.

## 4. Execution flows

A payment request enters `PaymentController`, passes JWT/method authorization, binds to `CreatePaymentRequest`, and reaches `PaymentService`. The service resolves the organization, validates the customer/sale or related references required by the request, calls `PaymentRepository`, and returns a `PaymentResponse`. A transaction request first verifies that the payment belongs to the authorized organization before persistence.

A refund flow reaches `RefundController` and `RefundService`. `RefundValidationPolicy` resolves either the payment amount or sale amount, reads already-refunded totals, subtracts them, rejects an amount above the remaining balance, and classifies the result as `FULL` or `PARTIAL`. The refund service persists the request and later authorization according to its state rules. The migration chain includes refund status and authorization permissions.

For sale completion, `SaleService.complete` obtains the available `SalePaymentPort`, checks payment-method type, prepares allocations, and calls `capture` with the deterministic sale completion key. Capture failure transitions the sale to `PAYMENT_FAILED`; successful capture is followed by inventory consumption and sale completion. This document does not claim an external gateway is connected.

## 5. Data, transactions, and security

Migrations `V20`–`V27` establish payment methods, payments, organization scoping, refunds, status length, and refund authorization permissions. `V80` seeds payment-transaction permissions. Payment amounts use `BigDecimal`; refund validation compares decimal amounts and prevents over-refund. Service write methods are transactional where required.

Controllers use `@PreAuthorize` authorities. Services use `CurrentUserContext` and repository methods that accept organization IDs. Payment records and refunds must never be queried by ID alone when the record is organization-owned. The service and repository checks are the security boundary; frontend filtering is not sufficient.

## 6. Errors and edge cases

Known cases include missing tenant context, payment not found, invalid method or status, amount validation failure, payment outside the organization, refund over the remaining balance, invalid refund state, repeated authorization, and optimistic version conflict. Known domain errors are mapped by controller advice; unexpected errors reach the shared exception handler.

Important unproven cases are external gateway timeout, provider duplicate callback, network retry, reconciliation mismatch, and a real concurrent double-refund race. These require an actual gateway contract and integration tests rather than a documentation assumption.

## 7. Tests and modification guide

Payment-specific tests are not as broad as the catalog and inventory service suite. The cross-Epic suite proves the sale payment boundary’s mocked/service behavior, but it does not certify an external payment provider. Add payment tests beside the relevant service, use real PostgreSQL integration tests for transaction and uniqueness behavior, and test refund authorization with two concurrent attempts.

To change a payment API, edit its DTO and controller, then the service validation and repository port. To change sale integration, modify `SalePaymentPort` and its adapter without importing payment persistence into `SaleService`. Add a Flyway migration for schema changes and preserve immutable transaction history through correction/reversal records rather than destructive edits.

## 8. Beginner summary

1. Payment services manage local payment records and refunds.
2. Refunds are limited by the original amount less earlier refunds.
3. Sale completion talks to a payment port rather than payment tables directly.
4. Organization scope and permission authorities protect payment data.
5. A real gateway integration is not proven by the current repository.

## 9. Technical summary

Epic 6 is a tenant-scoped payment/refund module with Spring REST services, BigDecimal amounts, jOOQ repositories, refund validation, authorization state, and a sale-facing capture port. Core local behavior exists, but external gateway capture, callback reconciliation, and full end-to-end payment/refund integration remain outside the verified boundary.

## References

[1]: ../../src/main/java/com/jvjhs/erp/payment/domain/validation/RefundValidationPolicy.java
[2]: ../../src/main/java/com/jvjhs/erp/payment/application/service/RefundService.java
[3]: ../../src/main/java/com/jvjhs/erp/sale/application/service/SalePaymentPort.java
[4]: ../../src/main/java/com/jvjhs/erp/sale/infrastructure/persistence/jooq/JooqSalePaymentPort.java
[5]: ../../src/main/resources/db/migration/V27__seed_refund_authorize_permission.sql
