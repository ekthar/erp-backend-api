/**
 * Pricing application services. {@link com.none.erp.pricing.application.service.PricingService}
 * is the thin public facade; the behaviour lives in single-responsibility collaborators:
 * <ul>
 *   <li>{@code PriceListCrudService} — price list/item CRUD, org-scoped target validation,
 *       audit trail and price-changed outbox events</li>
 *   <li>{@code PricingOrchestrationService} — the calculate/resolve pipeline in its fixed
 *       rule order (group price list, promotions, per-line discounts)</li>
 *   <li>{@code PriceResolutionService} — applicable price lookup and group-discount arithmetic</li>
 *   <li>{@code PromotionEvaluator} — promotion/coupon selection, usage-limit reservation,
 *       rule matching and reward computation</li>
 * </ul>
 */
package com.none.erp.pricing.application.service;
