# ADR-0002: Tolerated cross-module edges (the allowlists)

- **Status:** Accepted
- **Date:** 2026-09
- **Supersedes:** none; complements ADR-0001

## Context

ADR-0001 makes boundaries machine-enforced, but the codebase predates the guards: several
modules were built when services read sibling tables directly. Ripping all of that out in
one PR was too risky — much of it sits on the POS checkout hot path or is owned by epics
already in flight. The compromise, chosen in EPIC-C/FEAT-C, is **explicit, commented,
review-gated allowlists**: the guards fail on any *new* edge, and every tolerated edge
carries the owning epic as its reason.

Two allowlists exist and are kept deliberately separate:

1. **Package-level edges** — `ALLOWED_INTERNAL_EDGES` in
   `src/test/java/com/none/erp/architecture/ModuleBoundaryArchTest.java`. These tolerate
   Java-level dependencies onto another module's `..domain.repository..` /
   `..infrastructure.persistence..` packages (and suppress the same pairs in the cycle rule).
2. **Table-level edges** — `src/test/resources/architecture/module-table-boundary-allowlist.properties`.
   These tolerate SQL-level references to another module's tables. Bare entries are READ
   only; a cross-module WRITE requires an explicit `.write` marker so that promotion from
   read to write always surfaces in review.

## Decision

The following 18 package-level edges are tolerated as of this ADR. Each is listed with its
justification and its pruning classification:

| # | Edge | Justification / owning epic | Classification |
|---|------|------------------------------|----------------|
| 1 | `adjustment->inventory` | Stock adjustment posts inventory movements (pre-existing operational coupling) | Keep — operational posting pair; revisit with an `InventoryMovementContract` |
| 2 | `auth->user` | Users co-owned by auth+user (`users=auth,user` in the ownership map) | Permanent — by-design co-ownership |
| 3 | `coupon->pricing` | Coupon redemption is backed by pricing promotions (pre-existing) | Prunable Q1 — replace with `PricingContract` promotion lookup |
| 4 | `coupon->sale` | Redemption attribution reads the sale-recorded coupon snapshot (`sale_coupon_redemptions`, remediation) | Prunable Q2 — snapshot already exists; invert via a `SaleContract` read |
| 5 | `payment->sale` | Payment attribution to sale (reads `sales`) | Pending payment epic — attribution likely permanent, route via contract |
| 6 | `pricing->coupon` | Coupon-linked promotions read `coupons` during calculate | Prunable Q1 — inject coupon validity through a `CouponContract` |
| 7 | `product->barcode` | Catalog satellite wiring (pre-existing) | Prunable Q1 — satellites can consume a `ProductContract` instead |
| 8 | `product->brand` | Catalog satellite wiring (pre-existing) | Prunable Q1 — same as #7 |
| 9 | `product->category` | Catalog satellite wiring (pre-existing) | Prunable Q1 — same as #7 |
| 10 | `register->store` | Register is bound to a store (aggregation, pre-existing) | Keep — structural aggregation |
| 11 | `sale->inventory` | Stock reserve/release/consume during checkout (pre-existing operational) | Keep short-term — checkout hot path; extract a stock contract when stable |
| 12 | `sale->payment` | Payment capture inside the checkout transaction (`sale.payments.write`) | Pending payment epic — the genuine write makes this the hardest edge; own it in the epic |
| 13 | `sale->register` | Register-session validation during checkout | Keep — session is part of the sale aggregate's context |
| 14 | `sale->tax` | Server-authoritative GST: `DefaultSaleTaxContextResolver` reads tax `EffectiveTaxRateRepository` + `TaxRegistrationRepository` (PR #2) | Prunable Q2 — resolve via a `TaxContract` port |
| 15 | `sale->customer` | GST ship-to state: `CustomerAddressShipToStateResolver` reads `CustomerRepository` (PR #2) | Prunable Q2 — resolve via a `CustomerContract` port |
| 16 | `transfer->inventory` | Stock movement posting on transfer (pre-existing operational) | Keep — same treatment as #1 |
| 17 | `purchasing->accounting` | `AccountingPostingContract` consumed by purchasing; accounting consumes purchasing's `PurchaseReceivedEvent` (PR issue #73) | Keep — contract-mediated already; the residual edge is the contract import itself |
| 18 | `shared->auth` | Security infrastructure reads permissions for the auth cache | Permanent — cross-cutting concern |

The table-level allowlist adds further READ allowances that mirror or refine the above
(e.g. `sale.price_lists`/`sale.price_list_items` for checkout price resolution,
`reporting.sales` + six more source tables for EPIC-F projectors, `report.reporting_*` for
the EPIC-G query engine, `tax.*` lookups for document composition, `register.*` for the
V554 counter shift day report and privileged session close, `barcode.price_lists` /
`barcode.product_batches` for label MRP/our-price resolution per item 55) and exactly five
genuine cross-module WRITEs: sale→accounting posting (`journal_entries`,
`journal_entry_lines`, `accounts_receivable`), sale→payment (`payments`, `refunds`), and
sale→outbox (`outbox_events`).

### Process for changing an edge

- **New edge:** forbidden by default. Open an entry in both allowlists *with the epic name
  and a pruning note*, or (preferred) add a `*Contract` port instead.
- **Pruning an edge:** remove it from both the package edge set and the table allowlist in
  the same PR that introduces the contract; the guards make removal verifiable.
- **Pruning plan (next two quarters):** the Q1 batch (#3, #6, #7–#9) is pure read-lookup
  replacement — low risk, no transactional semantics. The Q2 batch (#4, #14, #15) touches
  checkout validation, so each gets its own PR with the existing sale module tests green
  and snapshot behaviour unchanged (#4 is already backed by the V511 snapshot tables).
  #5/#12 wait for the payment epic; #1/#10/#11/#13/#16–#18 are structural or permanent and
  are not scheduled.

## Consequences

- **Positive:** every tolerated coupling is greppable, reviewed, and dated by its reason
  string; the cycle rule keeps its teeth because only exact consumer→owner pairs are
  suppressed; the read/write asymmetry in the table allowlist means writes can never sneak
  through a read entry.
- **Negative:** the edge set is curated by hand and the properties files contain some
  duplicated blocks (e.g. repeated `register.*` V554 entries) — cleanup of those is
  cosmetic and must not be mixed into functional changes.
- **Risk:** edges classified "Keep" can accrete new consumers; review of any new import
  touching an allowlisted pair must check that the *table* referenced is the one named in
  the allowlist, not merely that the pair exists.
