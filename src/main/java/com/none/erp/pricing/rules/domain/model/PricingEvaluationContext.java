package com.none.erp.pricing.rules.domain.model;

import java.math.BigDecimal;
import java.util.Optional;

/**
 * The immutable facts a pricing rule evaluation runs against. Every section is
 * nullable: a condition that references an attribute of a null section (or a
 * null attribute value) simply does not match — it never throws. This lets the
 * engine evaluate a rule set against partial contexts (e.g. a catalog-only
 * preview with no line yet).
 *
 * @param product  catalog facts of the priced item (nullable)
 * @param line     order-line facts (nullable)
 * @param customer buyer facts (nullable)
 * @param store    selling-store facts (nullable)
 */
public record PricingEvaluationContext(Product product, Line line, Customer customer, Store store) {

    public record Product(Long categoryId, Long brandId, BigDecimal mrp) {
    }

    public record Line(BigDecimal quantity, BigDecimal amount) {
    }

    public record Customer(Long customerGroupId) {
    }

    public record Store(String stateCode) {
    }

    /**
     * A representative context used by the preview endpoint when the caller does
     * not supply one, so the DSL is demo-able with an empty body.
     */
    public static PricingEvaluationContext sample() {
        return new PricingEvaluationContext(
                new Product(1L, 1L, new BigDecimal("100.00")),
                new Line(BigDecimal.ONE, new BigDecimal("100.00")),
                new Customer(1L),
                new Store("KA"));
    }

    /**
     * Resolves a condition attribute name to its typed value. Returns empty when
     * the owning section or the value is null; unknown names also resolve to
     * empty (the parser rejects unknown attributes at write time anyway).
     */
    public Optional<Object> attribute(String name) {
        return switch (name) {
            case "product.categoryId" -> product == null ? Optional.empty()
                    : number(product.categoryId());
            case "product.brandId" -> product == null ? Optional.empty() : number(product.brandId());
            case "product.mrp" -> product == null ? Optional.empty() : number(product.mrp());
            case "line.quantity" -> line == null ? Optional.empty() : number(line.quantity());
            case "line.amount" -> line == null ? Optional.empty() : number(line.amount());
            case "customer.customerGroupId" -> customer == null ? Optional.empty()
                    : number(customer.customerGroupId());
            case "store.stateCode" -> store == null || store.stateCode() == null
                    ? Optional.empty()
                    : Optional.of(store.stateCode());
            default -> Optional.empty();
        };
    }

    private static Optional<Object> number(BigDecimal value) {
        return value == null ? Optional.empty() : Optional.of(value);
    }

    private static Optional<Object> number(Long value) {
        return value == null ? Optional.empty() : Optional.of(BigDecimal.valueOf(value));
    }
}
