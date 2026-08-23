# Epic 5 — POS Sales

## 1. Overview

Epic 5 owns the sale lifecycle used by the POS: create a draft, reserve stock, complete after successful payment capture, void an unfinished sale, and return goods from a completed sale. It also owns sale numbering, sale tax snapshots, sale-line totals, stale-price rejection, and the transactional outbox event produced on completion.

The sale service is deliberately connected to payments through `SalePaymentPort`, not directly to payment persistence. This is the integration boundary for Epic 6. The current code can ask an available payment adapter for payment-method information, capture, and an existing capture, but the integration is not claimed as complete here.

## 2. Beginner explanation

A draft sale is a saved basket. Creating it validates the register session, product/unit/batch references, backend prices, line arithmetic, and tax total. It reserves the sale quantity so another transaction cannot use it, but it does not reduce physical on-hand stock. Completion validates the current price again, validates payment allocations, delegates capture to the payment port, consumes reserved stock, marks the sale completed, writes an outbox record, and audits the state change. A draft or payment-failed sale can be voided and its reservation released. A completed sale cannot be voided; it must use the return workflow.

## 3. Architecture and flow

```mermaid
flowchart LR
    Client[POS client] --> Security[JWT and authority]
    Security --> Controller[SaleController]
    Controller --> SaleService[SaleService]
    SaleService --> Session[RegisterSessionRepository]
    SaleService --> Price[SalePriceRepository]
    SaleService --> Inventory[InventoryMovementService]
    SaleService --> PaymentPort[SalePaymentPort]
    SaleService --> SaleRepo[SaleRepository]
    SaleService --> TaxRepo[SaleTaxRepository]
    SaleService --> Outbox[SaleOutboxRepository]
    SaleService --> Audit[AuditLogWriter]
    SaleRepo --> DB[(PostgreSQL)]
```

Creation is transactional: idempotency key lock → existing-sale lookup → open-session validation → line construction and reference checks → authoritative current-price checks → tax reconciliation → sale-number allocation → sale insert → tax snapshot insert → stock reservation → audit. Completion is transactional around the local database work, but the payment adapter call is an integration boundary whose failure semantics must be coordinated with the payment implementation.

## 4. Files and classes

| File | Responsibility |
|---|---|
| `sale/application/dto/SaleDto.java` | Create, completion, return, void, tax, allocation, and response records. |
| `sale/application/service/SaleService.java` | Draft/create, complete, void, read/list, validation, reservation, mapping, and outbox orchestration. |
| `sale/application/service/SaleReturnService.java` | Completed-sale return validation and return workflow. |
| `sale/application/service/SaleFailureStateService.java` | Marks failed payment state and records the failure transition. |
| `sale/application/service/SalePaymentPort.java` | Payment-neutral port for method lookup, capture, and refund-related result types. |
| `sale/domain/model/Sale*.java` | Sale, line, tax, and return domain values. |
| `sale/domain/repository/*.java` | Sale number, sale, tax, return, price, and outbox ports. |
| `sale/infrastructure/persistence/jooq/*.java` | PostgreSQL/jOOQ implementations of those ports. |
| `sale/presentation/rest/SaleController.java` | `/api/v1/sales` routes and authorities. |
| `sale/presentation/rest/SaleExceptionHandler.java` | Known sale errors mapped to API responses. |
| `register/*` | Register and open-session validation used by sale creation/completion. |
| `inventory/*` | Reservation and consumption used by sale lifecycle. |

## 5. API routes

`SaleController` exposes `POST /api/v1/sales`, `POST /api/v1/sales/{id}/complete`, `POST /api/v1/sales/{id}/returns`, `POST /api/v1/sales/{id}/void`, `GET /api/v1/sales/{id}`, and `GET /api/v1/sales`. The request DTOs define line numbers, product/unit/batch IDs, quantity, free quantity, unit price, discount, taxable amount, tax amount, cost, tax snapshots, payment allocations, expected version, and idempotency fields. Validation annotations cover basic required values; `SaleService` performs cross-record and arithmetic validation.

## 6. Core methods

`create` locks the trimmed idempotency key and returns an existing sale on replay. It validates that the register session belongs to the register, is open, and has a compatible business date. `buildLines` calculates gross, checks discount and taxable amount reconciliation, computes net and margin, and builds `SaleLine`. `validateLineReferences` checks product, unit, and optional batch ownership through the movement repository. `validateDraftPrices` asks `SalePriceRepository.findCurrentPrice` for each line and rejects a stale client value. The service calculates totals, allocates a financial-year/store sequence in `SL-n` format, inserts the draft, persists tax snapshots, reserves quantity including free quantity, and audits creation.

`complete` accepts an already completed sale as an idempotent replay when the payment port can find the prior capture. Otherwise it permits only `DRAFT` or `PAYMENT_FAILED`, validates the open session, configured warehouse, current backend prices, and successful payment totals. It calls `SalePaymentPort.capture` with a deterministic `sale-completion:<id>` key. A thrown or unsuccessful capture marks `PAYMENT_FAILED`. After successful settlement, each line calls `consumeReserved` with the negative quantity plus free quantity, the sale status changes with the expected version, and `SALE_COMPLETED` is appended to the outbox. The old/new sale snapshots are audited.

`voidSale` is idempotent for an already voided sale, accepts only draft/payment-failed states, releases reservations, updates status using the expected version, and audits the transition. `list` validates paging and delegates filters to the repository. `toSaleEventJson` serializes the completion event; `mapToResponse` converts domain lines to API lines.

## 7. Database and security

Relevant migrations include `V53__add_sales_version_and_constraints.sql`, `V54__seed_sales_permissions.sql`, `V55__create_sale_sequences.sql`, `V56__harden_sales_returns_payment_compatibility.sql`, and `V57__add_sale_payment_capture_idempotency.sql`. They support versions, numbering, return/payment compatibility, and capture idempotency. PostgreSQL is authoritative for sale and outbox persistence.

Every service lookup uses the organization from `CurrentUserContext`, and repositories receive organization IDs. Controllers use method authorities. Sale totals use `BigDecimal` and line arithmetic uses two-decimal half-up rounding where the service explicitly sets scale. Completed history is not voided destructively.

## 8. Errors and edge cases

Known failures include missing organization/user context, missing or closed session, wrong register/date, missing warehouse, invalid references, stale prices, tax mismatch, invalid state, incomplete or invalid payment allocations, failed capture, settlement mismatch, insufficient reserved stock, and optimistic version conflict. The sale handler maps known domain failures; unexpected failures reach the shared handler.

Idempotency is handled for sale creation and completion capture. A retry with a different payload under the same key must not create a second result. Current code does not persist a full pricing-engine quote or coupon/promotion snapshot in the sale DTO. That is an explicit Epic 8 integration gap, not something this document should imply is present.

## 9. Tests

`SaleServiceTest`, `SaleReturnServiceTest`, and `SaleFailureStateServiceTest` cover core service behavior, stock reservations/consumption, state transitions, price validation, payment failure handling, returns, and mapping. The current suite does not provide complete MockMvc coverage, full payment-provider end-to-end coverage, or a real multi-session concurrency test for every sale and stock race.

## 10. How to modify

Change sale request/response fields in `SaleDto`; keep business validation in `SaleService` or `SaleReturnService`. Add new persistence operations to the sale repository ports and jOOQ adapters, and add a forward Flyway migration for schema changes. Preserve the `SalePaymentPort` boundary when integrating payment behavior. Any new stock effect must use inventory movement/reservation services and carry an idempotency key. Any new financial field must use decimal arithmetic and be included in historical snapshots/events.

## 11. Beginner summary

1. Draft creation reserves stock; completion consumes it.
2. Completed sales use returns rather than voiding.
3. The backend price is checked at draft creation and completion.
4. Payment is reached through a port, keeping Epic 6 separate.
5. A transactional outbox event and audit record accompany completion.

## 12. Technical summary

Epic 5 is a transactional POS workflow over jOOQ/PostgreSQL, register-session validation, inventory reservation/consumption, a payment-neutral capture port, tax snapshots, sale-number sequences, optimistic versions, outbox events, and audit snapshots. Core behavior is covered by service tests, while complete pricing-promotion integration and Epic 6 provider integration remain boundaries.

## References

[1]: ../../src/main/java/com/jvjhs/erp/sale/application/service/SaleService.java
[2]: ../../src/main/java/com/jvjhs/erp/sale/application/service/SalePaymentPort.java
[3]: ../../src/main/java/com/jvjhs/erp/sale/application/dto/SaleDto.java
[4]: ../../src/main/resources/db/migration/V57__add_sale_payment_capture_idempotency.sql
[5]: ../../src/test/java/com/jvjhs/erp/sale/application/service/SaleServiceTest.java
