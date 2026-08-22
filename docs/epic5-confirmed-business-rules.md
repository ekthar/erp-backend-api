# Epic 5 Confirmed Business Rules

These rules were confirmed for the backend implementation on 22 August 2026.

| Area | Confirmed rule |
|---|---|
| Sale number | Sequential per store using the `SL-1` style. The sequence starts at 1 for each store and resets every financial year. |
| Financial year | 1 April through 31 March, using the organization/store timezone. |
| Draft stock | A draft reserves both normal and free/promotional quantity. Reservation failure is rejected unless the warehouse allows negative stock. |
| Reservation release | A draft reservation is released only when the draft is explicitly voided. |
| Completion stock | On-hand stock is reduced only after successful completion. |
| Negative stock | Allowed only when the warehouse's `allow_negative_stock` setting is enabled. |
| Payments | Split payments are allowed. POS credit completion is not allowed. Successful payment allocations must cover the sale total. |
| Cash change | Cash may exceed the sale total and produces change. Non-cash payments may not exceed the remaining balance. |
| Price authority | The backend selling price is authoritative. A stale draft price is rejected at billing. Cashiers cannot override the backend selling price. |
| Discounts | Separate discounts are allowed and any cashier may apply them. A discount does not override the backend selling price. |
| Tax | Flutter-sent tax is accepted after basic validation and stored in the historical sale tax snapshot. |
| Draft void | Draft sales may be voided. |
| Completed sale | Completed sales cannot be voided; they use sale returns. |
| Returns | Full and partial returns are allowed. Total returned quantity cannot exceed the originally sold quantity. |
| Return refund | A return may be refunded through any payment method selected by the cashier. Refund amount is based on original stored sale values. |
| Return inventory | A completed return immediately restores on-hand inventory through a return movement. |
| Accounting | Sale completion creates a transactional outbox event for the accounting module. |
| Payment failure | Payment failure marks the sale `PAYMENT_FAILED` and keeps the reservation until explicit void. |
