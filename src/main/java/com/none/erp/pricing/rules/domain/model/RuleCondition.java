package com.none.erp.pricing.rules.domain.model;

import java.util.List;
import java.util.Optional;

/**
 * Parsed condition tree ({@code condition_json} in {@link RuleDefinition}).
 * Build instances through {@link RuleDsl}, which validates the JSON (including
 * attribute/operator compatibility) and reports errors with the offending path.
 */
public sealed interface RuleCondition {

    boolean matches(PricingEvaluationContext context);

    /** Conjunctive group: matches when every child matches. An empty group matches. */
    record All(List<RuleCondition> children) implements RuleCondition {
        @Override
        public boolean matches(PricingEvaluationContext context) {
            return children.stream().allMatch(child -> child.matches(context));
        }
    }

    /** Disjunctive group: matches when at least one child matches. An empty group never matches. */
    record Any(List<RuleCondition> children) implements RuleCondition {
        @Override
        public boolean matches(PricingEvaluationContext context) {
            return children.stream().anyMatch(child -> child.matches(context));
        }
    }

    /**
     * A single attribute/operator test. Attribute resolution and operator
     * semantics live in {@link RuleOp}; an attribute that is unavailable in the
     * context (null section or null value) never matches.
     */
    record Leaf(String attr, RuleOp op, Object value, List<Object> values) implements RuleCondition {
        @Override
        public boolean matches(PricingEvaluationContext context) {
            Optional<Object> actual = context.attribute(attr);
            if (actual.isEmpty()) {
                return false;
            }
            return op.test(actual.get(), value, values);
        }
    }
}
