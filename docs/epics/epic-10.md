# Epic 10 — Purchasing

## 1. Overview

Epic 10 brings supplier goods into the business through purchase orders, goods receipts, purchase invoices, landed-cost allocation, inventory movements, payable posting, and purchase returns. The current policy is explicit: a purchase order is created as `DRAFT`; an authorized approval endpoint changes it to `APPROVED`; receipt and invoice operations require approval.

The workflow is organization-scoped and transactional. It uses PostgreSQL/jOOQ repositories, inventory movement services, audit records, tax snapshots, and payable posting. Duplicate receipt/invoice/return lines are rejected, cumulative invoice quantities are checked against receipt quantities, and supplier invoice numbers are normalized and constrained by organization/supplier.

## 2. Beginner explanation

A purchase order is what the business asks a supplier to provide. A goods receipt records what physically arrived. A purchase invoice records the supplier’s bill against a receipt. A return records goods sent back. These stages must not be confused: an order is not stock, and a supplier invoice is not permission to receive more than was received.

The service first validates the organization and references. It locks the purchase order for concurrent receipt work, checks status and line quantities, and delegates database writes to a workflow repository. Invoice posting can affect inventory, tax/payable values, and audit history, so the service and repository operations are transactional. Returns reverse recorded quantities/costs using the source invoice/receipt history rather than current tax rates.

## 3. Architecture

```mermaid
flowchart LR
    Client --> Security[JWT and purchasing authorities]
    Security --> Controller[PurchasingController]
    Controller --> Purchasing[PurchasingService]
    Purchasing --> OrderRepo[PurchasingRepository]
    Purchasing --> WorkflowRepo[PurchasingWorkflowRepository]
    Purchasing --> Inventory[InventoryMovementService]
    Purchasing --> Payable[PayablePostingService]
    Purchasing --> Audit[AuditLogWriter]
    OrderRepo --> DB[(PostgreSQL)]
    WorkflowRepo --> DB
    Inventory --> DB
    Payable --> DB
```

## 4. Files and routes

| File | Responsibility |
|---|---|
| `purchasing/application/dto/PurchasingDto.java` | Order, line, receipt, invoice, return, and response records. |
| `purchasing/application/service/PurchasingService.java` | State, reference, duplicate-line, quantity, approval, and workflow orchestration. |
| `purchasing/application/service/PayablePostingService.java` | Supplier payable and ledger posting coordination. |
| `purchasing/domain/model/PurchaseOrder.java` | Purchase-order record. |
| `purchasing/domain/model/PurchaseOrderLine.java` | Order-line record with ordered/received quantity and cost. |
| `purchasing/domain/exception/PurchasingExceptions.java` | Typed not-found, state, version, validation, duplicate, and reference errors. |
| `purchasing/domain/repository/PurchasingRepository.java` | Order creation, lookup, numbering, references, and approval port. |
| `purchasing/domain/repository/PurchasingWorkflowRepository.java` | Receipt, invoice, return, locking, matching, and amount ports. |
| `purchasing/infrastructure/persistence/jooq/JooqPurchasingRepository.java` | Order SQL and mapping. |
| `purchasing/infrastructure/persistence/jooq/JooqPurchasingWorkflowRepository.java` | Workflow SQL, locks, matching, tax snapshots, and posting data. |
| `purchasing/presentation/rest/PurchasingController.java` | Purchasing HTTP routes. |
| `purchasing/presentation/rest/PurchasingExceptionHandler.java` | Structured purchasing errors. |

Routes are `POST /api/v1/purchasing/purchase-orders`, `POST /api/v1/purchasing/purchase-orders/{id}/approve`, `POST /api/v1/purchasing/purchase-orders/{id}/receipts`, `POST /api/v1/purchasing/purchase-orders/{id}/receipts/overage`, `POST /api/v1/purchasing/purchase-orders/{id}/invoices/{receiptId}`, `POST /api/v1/purchasing/purchase-returns`, and `GET /api/v1/purchasing/purchase-orders/{id}`.

## 5. Execution flows

Order creation resolves organization context, validates store/supplier/warehouse/product/unit references, rejects invalid lines, allocates an organization/store/financial-year order number, creates a `DRAFT` order, and audits it. Approval loads the organization-owned order, requires `DRAFT`, performs an atomic expected-state/version update, reloads the approved order, and audits the transition.

Receipt loads the order with a row lock, requires `APPROVED`, rejects duplicate product/unit lines, checks each line against ordered outstanding quantity, and rejects overage unless the dedicated overage route and authority are used with a non-blank reason. The receipt stores approval actor/reason when overage is authorized, adds inventory through the inventory movement service, and records audit information.

Invoice loads and locks the approved order, verifies supplier match, requires each invoice line to reference a receipt line, rejects duplicate receipt-line IDs, normalizes and checks the supplier invoice number, verifies the receipt belongs to the order/supplier, and checks quantity/cost against the actual receipt and cumulative earlier invoices. It calculates subtotal/tax/grand total, persists tax snapshots, updates inventory/payable mappings as configured, and writes a transactionally consistent result.

Return validates the receipt, exact product/unit/batch/quantity/cost references, and remaining quantity after earlier returns. It requires a posted purchase-invoice line, uses stored tax snapshots, creates the return, creates negative inventory movements, and posts the supplier payable reversal. Current policy does not invent a different landed-cost or GST credit-note treatment; the persisted source values are the authority.

## 6. Integrity, database, and accounting

Migrations `V64`–`V70` establish purchasing hardening, permissions, ledger mappings, return unit/tax snapshots, over-receipt approval, and landed-cost support. `V81__add_purchase_order_approval.sql` adds the explicit approval permission/state rule. `V82__harden_purchase_invoice_matching.sql` adds supplier invoice uniqueness and invoice-line lookup support.

The purchase order lock protects receipt validation against concurrent receipts. Versioned approval prevents a stale approval update. Database uniqueness protects normalized supplier invoice numbers by organization and supplier. Invoice matching is cumulative rather than merely checking the current request against a single receipt quantity. Payable posting uses organization-owned active account mappings and must maintain debit/credit equality; missing mappings fail safely.

Landed cost is allocated by the current service/repository policy and is restricted to the configured inventory-cost treatment. Supplier payments remain outside this Epic’s implementation.

## 7. Libraries, errors, security, and edge cases

Spring MVC, Security, Validation, transactions, jOOQ, Jackson audit serialization, PostgreSQL/Flyway, and the inventory services are used. Errors include missing organization/order/receipt, invalid state, version conflict, wrong supplier, missing receipt-line reference, duplicate lines, duplicate supplier invoice number, quantity/cost mismatch, unauthorized overage, missing accounting mapping, and return over-quantity. The purchasing handler maps typed domain errors to not-found, conflict, or bad-request responses.

All order/receipt/invoice/return queries are organization-scoped. Controllers use permission authorities, including the explicit over-receipt authority. The service must be the authority for state and reference checks; client filtering is not a tenant boundary.

Edge cases covered include draft receipt/invoice rejection, repeated approval, duplicate lines within one request, repeated invoice numbers, invoice quantities across multiple invoices, partial receipts, authorized overage, returns after earlier returns, and missing tax/account mappings. Full multi-transaction PostgreSQL race tests remain incomplete.

## 8. Tests and modification guide

`PurchasingServiceTest` covers draft/approval behavior, reference validation, receipt/invoice/return duplicate-line rejection, supplier invoice checks, and over-receipt policy. `ErpBackendApplicationTests` applies the complete migration sequence to a fresh PostgreSQL container. Missing enterprise coverage includes full repository integration tests for every tenant predicate, rollback tests covering all side effects, real concurrent receipt/invoice/return sessions, and accounting reconciliation tests against production-like data.

To change purchasing input, edit `PurchasingDto`. To change business state/quantity rules, edit `PurchasingService`. To change SQL matching, locks, or tax snapshots, extend `PurchasingWorkflowRepository` and its jOOQ implementation. Add a new Flyway migration for schema changes. Keep returns tied to posted source history and do not recalculate historical tax with current rates.

## 9. Summaries

For beginners: order what you need, approve it, receive what arrived, invoice only received lines, and return only previously invoiced goods. Each step creates auditable history.

For developers: Epic 10 is a tenant-scoped transactional workflow with explicit draft approval, row locking, versioned state, cumulative receipt matching, normalized supplier invoice uniqueness, tax snapshots, inventory movement integration, landed-cost handling, payable posting, and return reversal. Supplier payments and full enterprise concurrency/rollback proof remain outside the verified scope.

## References

[1]: ../../src/main/java/com/jvjhs/erp/purchasing/application/service/PurchasingService.java
[2]: ../../src/main/java/com/jvjhs/erp/purchasing/infrastructure/persistence/jooq/JooqPurchasingWorkflowRepository.java
[3]: ../../src/main/java/com/jvjhs/erp/purchasing/domain/repository/PurchasingWorkflowRepository.java
[4]: ../../src/main/resources/db/migration/V81__add_purchase_order_approval.sql
[5]: ../../src/main/resources/db/migration/V82__harden_purchase_invoice_matching.sql
[6]: ../../src/test/java/com/jvjhs/erp/purchasing/application/service/PurchasingServiceTest.java
