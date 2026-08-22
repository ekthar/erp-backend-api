# Epic 10 — Purchasing Contract

Epic 10 is backend-only and organization-scoped. Purchase orders use supplier, store, warehouse, product, unit, quantity, and cost references. Submitted purchase orders are immediately approved under the selected business rule; authorized edits remain versioned and auditable.

The intended lifecycle supports partial receipts, outstanding quantities, actual receipt cost, optional batch/expiry capture, and authorized over-receipt. Landed costs are allocated by item extended cost. Purchase invoices use three-way matching against purchase orders and goods receipts, reuse the GST tax engine, enforce supplier-and-organization invoice-number uniqueness, and post payables through the existing accounting seam. Supplier payments are out of scope.

Stock is selected to enter inventory only when the purchase invoice is posted. The goods receipt remains the source document, and the resulting stock-in movement must reference both the invoice and GRN. This preserves the selected timing rule while retaining inventory traceability. Concurrent receipt and invoice operations must use row locks or version checks.

Purchase returns are included against received goods. A return reverses stock through an auditable movement and creates a supplier credit document reversing the payable impact. Posted documents are corrected through reversal/revision records rather than destructive edits. No Flutter changes or remote branch pushes are part of this epic.

The initial available route is `POST /api/v1/purchasing/purchase-orders` with `purchase-orders:create` and `GET /api/v1/purchasing/purchase-orders/{id}` with `purchase-orders:read`. The forward migrations are `V64__harden_purchasing.sql` and `V65__seed_purchasing_permissions.sql`.
