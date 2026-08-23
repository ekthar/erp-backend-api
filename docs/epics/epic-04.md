# Epic 4 — Warehouses and Inventory

## 1. Epic overview

Epic 4 represents where goods are kept and how stock changes over time. Warehouses belong to stores, locations organize warehouse space, and inventory balances represent the current quantity for a warehouse/product/batch/unit scope. Inventory movements are the audit history: receiving, sale, return, damage, adjustment, transfer, and reversal are recorded as events rather than being represented only by an overwritten balance.

The implementation treats PostgreSQL as the source of truth. `InventoryMovementService` validates references, normalizes movement types, enforces movement direction, locks the relevant inventory scope, checks idempotency, changes the balance with optimistic retries, creates a movement record, and writes audit entries. The service has separate paths for ordinary movements, reservation consumption, reservations/releases, and reversals.

The core inventory implementation is present and covered by focused service tests. Full database concurrency coverage for every movement, transfer, adjustment, and reversal path is not present.

## 2. Beginner explanation

A warehouse is a place owned by a store. A location can describe a shelf or section inside a warehouse. A balance is the current quantity. A movement is an explanation of why the balance changed. For example, a receiving movement adds stock, a sale movement subtracts stock, and a reversal movement applies the opposite quantity of an earlier movement without deleting that earlier history.

A reservation is a quantity held for a draft sale. It is tracked separately from on-hand quantity. Epic 5 uses `reserve` while a sale is draft and `consumeReserved` after successful completion. If the draft is voided, Epic 5 calls `releaseReservation`. This separation is important because a draft must not reduce physical stock before completion.

Idempotency means that a client can safely retry a request using the same key. The service looks for a previously posted movement with that key. If all relevant request attributes match, it returns the existing result. If the same key is reused for a different movement, it raises an idempotency conflict rather than applying a second stock change.

## 3. Architecture and data flow

```mermaid
flowchart LR
    Client[POS or ERP client]
    Security[JWT and permission checks]
    Controller[Inventory or warehouse controller]
    Service[Inventory service]
    Balance[InventoryBalanceRepository]
    Movement[InventoryMovementRepository]
    Jooq[jOOQ adapters]
    Postgres[(PostgreSQL)]
    Audit[AuditLogWriter]

    Client --> Security --> Controller --> Service
    Service --> Balance
    Service --> Movement
    Balance --> Jooq
    Movement --> Jooq
    Jooq --> Postgres
    Service --> Audit
```

A movement post follows this sequence:

1. The controller binds the request and Spring Security checks authentication and authority.
2. The service resolves the organization context and rejects zero or missing quantities.
3. The movement type, reference type, idempotency key, and timestamp are normalized or defaulted.
4. Warehouse, product, unit, and optional batch ownership is validated.
5. The repository resolves the complete inventory scope and the balance row is locked.
6. The idempotency key is locked and an existing movement is checked.
7. A duplicate matching request returns the existing movement and current balance.
8. A new movement changes the balance using optimistic-version retries, then inserts the event.
9. Audit entries are written for both the movement and balance.
10. The response maps both records into DTOs.

## 4. Relevant repository structure

### Warehouse and location

| Path | Purpose |
|---|---|
| `warehouse/application/dto/WarehouseDto.java` | Warehouse request and response records. |
| `warehouse/application/service/WarehouseService.java` | Organization-scoped warehouse lifecycle and validation. |
| `warehouse/domain/model/Warehouse.java` | Warehouse state, store relationship, active state, and version. |
| `warehouse/domain/repository/WarehouseRepository.java` | Persistence port. |
| `warehouse/infrastructure/persistence/jooq/JooqWarehouseRepository.java` | PostgreSQL adapter. |
| `warehouse/presentation/rest/WarehouseController.java` | Warehouse HTTP routes. |
| `warehouse/presentation/rest/WarehouseExceptionHandler.java` | Structured warehouse errors. |
| `location/application/dto/WarehouseLocationDto.java` | Location requests and responses. |
| `location/application/service/WarehouseLocationService.java` | Location hierarchy and lifecycle. |
| `location/domain/model/WarehouseLocation.java` | Location data and parent relationship. |
| `location/domain/repository/WarehouseLocationRepository.java` | Location persistence port. |
| `location/infrastructure/persistence/jooq/JooqWarehouseLocationRepository.java` | Location PostgreSQL adapter. |
| `location/presentation/rest/WarehouseLocationController.java` | Location routes. |
| `location/presentation/rest/WarehouseLocationExceptionHandler.java` | Location errors. |

### Inventory, adjustments, and transfers

| Path | Purpose |
|---|---|
| `inventory/application/dto/InventoryDto.java` | Balance, movement, reversal, and post-response DTOs. |
| `inventory/application/service/InventoryBalanceService.java` | Balance lookup and balance-specific operations. |
| `inventory/application/service/InventoryMovementService.java` | Movement, reservation, consumption, release, reversal, idempotency, and audit orchestration. |
| `inventory/domain/model/InventoryBalance.java` | Quantity, reserved quantity, and optimistic version. |
| `inventory/domain/model/InventoryMovement.java` | Immutable movement history values. |
| `inventory/domain/model/InventoryScope.java` | Resolved organization/store/warehouse/product/batch/unit scope. |
| `inventory/domain/repository/InventoryBalanceRepository.java` | Balance persistence port. |
| `inventory/domain/repository/InventoryMovementRepository.java` | Movement persistence port. |
| `inventory/infrastructure/persistence/jooq/JooqInventoryBalanceRepository.java` | Balance SQL and locking. |
| `inventory/infrastructure/persistence/jooq/JooqInventoryMovementRepository.java` | Movement SQL, idempotency, references, and mapping. |
| `inventory/presentation/rest/InventoryBalanceController.java` | Balance routes. |
| `inventory/presentation/rest/InventoryMovementController.java` | Movement and reversal routes. |
| `inventory/presentation/rest/InventoryExceptionHandler.java` | Inventory errors. |
| `adjustment/*` | Draft/approval adjustment workflow and variance posting. |
| `transfer/*` | Inter-warehouse transfer lifecycle and movement creation. |

## 5. API entry points

| Controller | Routes in the source |
|---|---|
| `WarehouseController` | `POST /api/v1/warehouses`, `GET /api/v1/warehouses/{id}`, `GET /api/v1/warehouses`, `PUT /api/v1/warehouses/{id}`, `POST /api/v1/warehouses/{id}/activate`, `POST /api/v1/warehouses/{id}/deactivate` |
| `WarehouseLocationController` | `POST /api/v1/warehouse-locations`, `GET /api/v1/warehouse-locations/{id}`, `GET /api/v1/warehouse-locations`, `PUT /api/v1/warehouse-locations/{id}`, `POST /api/v1/warehouse-locations/{id}/activate`, `POST /api/v1/warehouse-locations/{id}/deactivate` |
| `InventoryBalanceController` | `GET /api/v1/inventory/balances/{id}`, `GET /api/v1/inventory/balances` |
| `InventoryMovementController` | `POST /api/v1/inventory/movements`, `POST /api/v1/inventory/movements/{id}/reverse`, `GET /api/v1/inventory/movements/{id}`, `GET /api/v1/inventory/movements` |
| `StockAdjustmentController` | `POST /api/v1/stock-adjustments`, `GET /api/v1/stock-adjustments/{id}`, `GET /api/v1/stock-adjustments`, `PUT /api/v1/stock-adjustments/{id}`, `POST /api/v1/stock-adjustments/{id}/approve` |
| `StockTransferController` | `POST /api/v1/stock-transfers`, `GET /api/v1/stock-transfers/{id}`, `GET /api/v1/stock-transfers`, `PUT /api/v1/stock-transfers/{id}`, `POST /api/v1/stock-transfers/{id}/ship`, `POST /api/v1/stock-transfers/{id}/receive` |

The controllers use `@PreAuthorize` authorities. The source annotations, not this document, are the definitive permission names for each individual method. All tenant-scoped requests require an organization context through the shared security layer.

## 6. Important classes and methods

### `InventoryMovementService`

The constructor injects `InventoryMovementRepository`, `InventoryBalanceRepository`, `AuditLogWriter`, and `ObjectMapper`. The service keeps movement rules in one place rather than allowing controllers or repositories to decide whether a quantity is positive or negative.

`post(CreateMovementRequest)` accepts a movement request, validates quantity and reference fields, resolves the organization and scope, locks the balance/idempotency key, and handles either idempotent replay or a new balance/event write. `consumeReserved` requires a negative `SALE` quantity and reduces the balance from reserved stock after a completed sale. `reserve` requires a positive quantity and increases reserved quantity. `releaseReservation` subtracts reserved quantity. `reverse` locks the original movement, rejects reversal-of-reversal, detects an existing idempotent reversal, applies the negated quantity, and creates a `REVERSAL` event pointing to the original movement.

`get` and `list` map movement history. `list` validates page/size, validates optional warehouse/product references, counts, fetches a page, and returns `PageResponse`. `applyDeltaWithRetry` handles a missing balance, negative-stock policy, optimistic-version update, and a bounded retry count. `validateMovementType` ensures allowed types and signs: inbound types cannot be negative, while `OUT`, `SALE`, and `DAMAGE` cannot be positive. `validateReferences` checks that the warehouse/product/unit/batch belong to the current organization and product.

The audit helpers serialize meaningful movement and balance snapshots with Jackson. If serialization fails, the service raises an internal error rather than writing an incomplete audit record.

### Adjustments and transfers

`StockAdjustmentService` manages a controlled variance workflow: it validates warehouse/product/unit/batch references, computes or validates variance, uses status and expected versions, and posts the resulting movement when approved. `StockTransferService` validates source and destination warehouses, prevents same-warehouse transfers and cross-store violations where the rules reject them, and uses lifecycle methods for ship/receive. Their domain exception classes make invalid state, duplicate records, missing references, and version conflicts explicit.

The detailed method list can be read directly from `adjustment/application/service/StockAdjustmentService.java` and `transfer/application/service/StockTransferService.java`; this avoids treating class names as proof of behavior.

## 7. Libraries actually used

| Library | Actual use |
|---|---|
| Spring MVC | HTTP binding for JSON requests and responses. |
| Spring Security | JWT authentication and permission authorities. |
| Jakarta Validation | Basic request constraints. |
| Spring transactions | Atomic movement, adjustment, transfer, reservation, and reversal workflows. |
| jOOQ | SQL queries, row locking, inserts, updates, and mappings. |
| Jackson | Audit snapshot serialization. |
| PostgreSQL/Flyway | Balances, movements, constraints, indexes, and migration history. |
| Testcontainers | Fresh PostgreSQL application-context validation. |

## 8. Database and migrations

The main inventory hardening migrations are `V42__add_warehouse_location_locking.sql`, `V45__harden_inventory_balances_and_movements.sql`, `V48__add_adjustment_transfer_locking.sql`, `V51__add_inventory_movement_reversals.sql`, and permission seeds `V43`, `V44`, `V46`, `V47`, `V49`, and `V50`. These migrations add the database-side structures needed for location/version handling, balances, movement history, reversal references, idempotency, and permissions.

The service’s optimistic retry is not a replacement for the database constraint/version check. A concurrent update that loses its expected version is retried a bounded number of times and then returns a conflict. Movement idempotency and reversal uniqueness protect against duplicate business effects. The exact column names and constraints should always be read from the migration currently applied to the target database.

## 9. Error handling, security, and edge cases

Known failures include missing organization context, invalid quantity, unsupported movement type, incorrect sign, missing warehouse/product/unit/batch, insufficient stock, duplicate/idempotency conflict, already reversed movement, stale version, invalid adjustment/transfer state, and invalid warehouse relationships. Module handlers produce structured API errors; unexpected exceptions reach the shared handler.

A tenant boundary is applied in the service and repository. The client cannot choose another organization merely by supplying an ID in a request. Movement records include source/reference data so later users can trace why stock changed. Completed sale consumption uses an idempotency key derived from the sale/line boundary in Epic 5.

Edge cases handled include replaying the same movement key, replaying a reversal key, attempting to reverse a reversal, insufficient stock when negative stock is disabled, and an initially missing balance. The current tests do not prove every two-session PostgreSQL race; that remains a production-readiness test requirement.

## 10. Tests

`InventoryBalanceServiceTest` covers balance-service behavior and `InventoryMovementServiceTest` covers movement validation, idempotency, stock changes, reservations, releases, reversals, and mapping. `StockAdjustmentServiceTest`, `StockTransferServiceTest`, `WarehouseServiceTest`, and `WarehouseLocationServiceTest` cover their corresponding application rules. The application-context test applies the complete Flyway chain to a fresh PostgreSQL container.

The test suite does not currently provide a complete MockMvc matrix for every inventory route, a repository integration test for every organization predicate, or a stress/concurrency test with multiple real database transactions.

## 11. How to modify Epic 4

Change movement rules in `InventoryMovementService` and update `InventoryExceptions` when a new failure is meaningful. Add persistence behavior to the repository interface first, then implement it in the jOOQ adapter. Any new stock-affecting operation should record a movement rather than directly overwriting a balance. Any retryable operation needs an idempotency key and a test proving a repeated request has one effect. Add a Flyway migration for schema changes and test both the service rule and a fresh-container migration path.

## 12. Beginner summary

1. A balance is the current quantity; a movement is the auditable reason it changed.
2. Draft sales reserve stock, while completed sales consume the reservation.
3. Every movement is organization-scoped and reference-validated.
4. Idempotency and optimistic locking protect against retries and concurrent writes.
5. Reversals add compensating history instead of deleting the original movement.

## 13. Technical summary

Epic 4 uses transactional Spring services, repository ports, jOOQ/PostgreSQL adapters, balance row locking, optimistic retries, movement idempotency, and audit snapshots. It supports warehouse/location administration, movements, reservations, reversals, adjustments, and transfers. Core behavior is test-green; comprehensive real-database concurrency and API authorization coverage remain future verification work.

## References

[1]: ../../src/main/java/com/jvjhs/erp/inventory/application/service/InventoryMovementService.java
[2]: ../../src/main/java/com/jvjhs/erp/inventory/domain/repository/InventoryBalanceRepository.java
[3]: ../../src/main/java/com/jvjhs/erp/inventory/domain/repository/InventoryMovementRepository.java
[4]: ../../src/main/resources/db/migration/V45__harden_inventory_balances_and_movements.sql
[5]: ../../src/test/java/com/jvjhs/erp/inventory/application/service/InventoryMovementServiceTest.java
