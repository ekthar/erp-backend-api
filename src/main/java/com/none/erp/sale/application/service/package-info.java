/**
 * Sale application services. {@link com.none.erp.sale.application.service.SaleService} is the
 * thin public facade (draft creation, reads, void, recalculate, completion entry point);
 * the behaviour lives in single-responsibility collaborators:
 * <ul>
 *   <li>{@code SaleValidationService} — register-session, line-reference, price-freshness,
 *       payment-coverage and client-total-reconciliation validations</li>
 *   <li>{@code SaleStockService} — stock reserve/release/consume inventory movements</li>
 *   <li>{@code SaleCompletionService} — payment capture with idempotency and the checkout
 *       finalization side effects</li>
 *   <li>{@code SaleCalculator} / {@code SaleTaxContextResolver} — authoritative totals and
 *       tax computation</li>
 *   <li>{@code SaleRecalculationService} — draft recalculation and persistence</li>
 * </ul>
 */
package com.none.erp.sale.application.service;
