package com.none.erp.pricing.rules.application.service;

import com.none.erp.pricing.rules.domain.exception.PricingRuleExceptions;
import com.none.erp.pricing.rules.domain.model.PricingEvaluationContext;
import com.none.erp.pricing.rules.domain.model.RuleDefinition;
import com.none.erp.pricing.rules.domain.model.RuleDsl;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Pure evaluator tests: the full condition-operator matrix, all/any nesting,
 * stop_on_match ordering and the effective price sequence. No mocks needed —
 * the evaluator has no collaborators by design.
 */
class PricingRuleEvaluatorTest {

    private final PricingRuleEvaluator evaluator = new PricingRuleEvaluator();

    private static RuleDefinition rule(long id, int priority, String conditionJson,
                                       String actionJson, boolean stopOnMatch) {
        return new RuleDefinition(id, 42L, "rule-" + id, priority, "ACTIVE",
                null, null, conditionJson, actionJson, stopOnMatch, 0L,
                null, null, null, null);
    }

    private static PricingEvaluationContext context() {
        return new PricingEvaluationContext(
                new PricingEvaluationContext.Product(10L, 20L, new BigDecimal("200.00")),
                new PricingEvaluationContext.Line(new BigDecimal("5"), new BigDecimal("900.00")),
                new PricingEvaluationContext.Customer(7L),
                new PricingEvaluationContext.Store("KA"));
    }

    private boolean matches(String conditionJson) {
        return RuleDsl.parseCondition(conditionJson, "condition_json").matches(context());
    }

    // ------------------------------------------------------------------
    // Condition operator matrix (each op, positive + negative)
    // ------------------------------------------------------------------

    @Test
    void eqMatchesOnlyEqualNumericAttribute() {
        assertThat(matches("{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":10}")).isTrue();
        assertThat(matches("{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":11}")).isFalse();
    }

    @Test
    void neqInvertsEquality() {
        assertThat(matches("{\"attr\":\"product.brandId\",\"op\":\"neq\",\"value\":21}")).isTrue();
        assertThat(matches("{\"attr\":\"product.brandId\",\"op\":\"neq\",\"value\":20}")).isFalse();
    }

    @Test
    void inAndNotinTestMembership() {
        assertThat(matches("{\"attr\":\"product.categoryId\",\"op\":\"in\",\"values\":[10,30]}")).isTrue();
        assertThat(matches("{\"attr\":\"product.categoryId\",\"op\":\"in\",\"values\":[11,30]}")).isFalse();
        assertThat(matches("{\"attr\":\"product.categoryId\",\"op\":\"notin\",\"values\":[11,30]}")).isTrue();
        assertThat(matches("{\"attr\":\"product.categoryId\",\"op\":\"notin\",\"values\":[10,30]}")).isFalse();
    }

    @Test
    void orderingOpsCompareNumerically() {
        assertThat(matches("{\"attr\":\"line.quantity\",\"op\":\"gt\",\"value\":5}")).isFalse();
        assertThat(matches("{\"attr\":\"line.quantity\",\"op\":\"gte\",\"value\":5}")).isTrue();
        assertThat(matches("{\"attr\":\"line.quantity\",\"op\":\"lt\",\"value\":5}")).isFalse();
        assertThat(matches("{\"attr\":\"line.quantity\",\"op\":\"lte\",\"value\":5}")).isTrue();
        assertThat(matches("{\"attr\":\"line.amount\",\"op\":\"lte\",\"value\":1000}")).isTrue();
        assertThat(matches("{\"attr\":\"line.amount\",\"op\":\"gt\",\"value\":1000}")).isFalse();
    }

    @Test
    void betweenIsInclusiveOnBothBounds() {
        assertThat(matches("{\"attr\":\"line.amount\",\"op\":\"between\",\"value\":[100,900]}")).isTrue();
        assertThat(matches("{\"attr\":\"line.amount\",\"op\":\"between\",\"value\":[900,1000]}")).isTrue();
        assertThat(matches("{\"attr\":\"line.amount\",\"op\":\"between\",\"value\":[1000,2000]}")).isFalse();
    }

    @Test
    void stringAttributesSupportEqualityAndMembership() {
        assertThat(matches("{\"attr\":\"store.stateCode\",\"op\":\"eq\",\"value\":\"KA\"}")).isTrue();
        assertThat(matches("{\"attr\":\"store.stateCode\",\"op\":\"eq\",\"value\":\"MH\"}")).isFalse();
        assertThat(matches("{\"attr\":\"store.stateCode\",\"op\":\"in\",\"values\":[\"KA\",\"MH\"]}")).isTrue();
        assertThat(matches("{\"attr\":\"customer.customerGroupId\",\"op\":\"eq\",\"value\":7}")).isTrue();
    }

    // ------------------------------------------------------------------
    // Unknown attr/op and malformed leaves -> precise 400-grade errors
    // ------------------------------------------------------------------

    @Test
    void unknownAttributeIsRejectedWithTheOffendingPath() {
        assertThatThrownBy(() -> RuleDsl.parseCondition(
                "{\"all\":[{\"attr\":\"product.sku\",\"op\":\"eq\",\"value\":1}]}",
                "condition_json"))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("condition_json.all[0].attr")
                .hasMessageContaining("unknown attribute 'product.sku'");
    }

    @Test
    void unknownOperatorIsRejectedWithTheOffendingPath() {
        assertThatThrownBy(() -> RuleDsl.parseCondition(
                "{\"attr\":\"line.quantity\",\"op\":\"matches\",\"value\":3}",
                "condition_json"))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("condition_json.op")
                .hasMessageContaining("unknown operator 'matches'");
    }

    @Test
    void orderingOperatorOnStringAttributeIsRejected() {
        assertThatThrownBy(() -> RuleDsl.parseCondition(
                "{\"attr\":\"store.stateCode\",\"op\":\"gte\",\"value\":\"KA\"}",
                "condition_json"))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("not supported for string attribute");
    }

    @Test
    void typeMismatchedValueIsRejected() {
        assertThatThrownBy(() -> RuleDsl.parseCondition(
                "{\"attr\":\"line.quantity\",\"op\":\"eq\",\"value\":\"three\"}",
                "condition_json"))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("condition_json.value must be a number");
    }

    @Test
    void invertedBetweenBoundsAreRejected() {
        assertThatThrownBy(() -> RuleDsl.parseCondition(
                "{\"attr\":\"line.quantity\",\"op\":\"between\",\"value\":[10,1]}",
                "condition_json"))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("inverted");
    }

    @Test
    void inWithoutValuesArrayIsRejected() {
        assertThatThrownBy(() -> RuleDsl.parseCondition(
                "{\"attr\":\"product.categoryId\",\"op\":\"in\",\"value\":10}",
                "condition_json"))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("values must be a non-empty array");
    }

    // ------------------------------------------------------------------
    // all / any nesting
    // ------------------------------------------------------------------

    @Test
    void nestedAllAnyGroupsEvaluateRecursively() {
        assertThat(matches("{\"all\":["
                + "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":10},"
                + "{\"any\":["
                + "{\"attr\":\"line.quantity\",\"op\":\"gte\",\"value\":3},"
                + "{\"attr\":\"line.amount\",\"op\":\"gte\",\"value\":5000}]}"
                + "]}")).isTrue();
        assertThat(matches("{\"all\":["
                + "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":10},"
                + "{\"any\":["
                + "{\"attr\":\"line.quantity\",\"op\":\"gte\",\"value\":50},"
                + "{\"attr\":\"line.amount\",\"op\":\"gte\",\"value\":5000}]}"
                + "]}")).isFalse();
        assertThat(matches("{\"any\":["
                + "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":99},"
                + "{\"attr\":\"store.stateCode\",\"op\":\"eq\",\"value\":\"KA\"}]}"
                + "}")).isTrue();
    }

    @Test
    void conditionsOnNullSectionsNeverMatch() {
        PricingEvaluationContext partial = new PricingEvaluationContext(
                new PricingEvaluationContext.Product(10L, 20L, new BigDecimal("200.00")),
                null, null, null);
        assertThat(RuleDsl.parseCondition(
                "{\"attr\":\"store.stateCode\",\"op\":\"eq\",\"value\":\"KA\"}",
                "condition_json").matches(partial)).isFalse();
        assertThat(RuleDsl.parseCondition(
                "{\"attr\":\"line.quantity\",\"op\":\"gte\",\"value\":1}",
                "condition_json").matches(partial)).isFalse();
        assertThat(RuleDsl.parseCondition(
                "{\"any\":[{\"attr\":\"store.stateCode\",\"op\":\"eq\",\"value\":\"KA\"}]}",
                "condition_json").matches(partial)).isFalse();
    }

    // ------------------------------------------------------------------
    // stop_on_match and priority ordering
    // ------------------------------------------------------------------

    @Test
    void matchingRuleWithStopOnMatchSkipsLowerPriorityRules() {
        var result = evaluator.evaluate(List.of(
                rule(1, 1, "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":10}",
                        "{\"type\":\"PERCENT_OFF\",\"value\":10}", true),
                rule(2, 2, "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":10}",
                        "{\"type\":\"AMOUNT_OFF\",\"value\":50}", false)),
                context());

        assertThat(result.matches()).hasSize(1);
        assertThat(result.matches().get(0).ruleId()).isEqualTo(1L);
        assertThat(result.effectivePrice()).isEqualByComparingTo("180.0");
    }

    @Test
    void nonMatchingRuleWithStopOnMatchDoesNotStopEvaluation() {
        var result = evaluator.evaluate(List.of(
                rule(1, 1, "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":99}",
                        "{\"type\":\"PERCENT_OFF\",\"value\":10}", true),
                rule(2, 2, "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":10}",
                        "{\"type\":\"AMOUNT_OFF\",\"value\":50}", false)),
                context());

        assertThat(result.matches()).hasSize(1);
        assertThat(result.matches().get(0).ruleId()).isEqualTo(2L);
        assertThat(result.effectivePrice()).isEqualByComparingTo("150.0");
    }

    @Test
    void rulesAreWalkedInPriorityOrderThenId() {
        var result = evaluator.evaluate(List.of(
                rule(2, 1, "{\"attr\":\"product.brandId\",\"op\":\"gte\",\"value\":1}",
                        "{\"type\":\"AMOUNT_OFF\",\"value\":1}", false),
                rule(1, 1, "{\"attr\":\"product.brandId\",\"op\":\"gte\",\"value\":1}",
                        "{\"type\":\"AMOUNT_OFF\",\"value\":2}", false),
                rule(3, 0, "{\"attr\":\"product.brandId\",\"op\":\"gte\",\"value\":1}",
                        "{\"type\":\"AMOUNT_OFF\",\"value\":3}", false)),
                context());

        assertThat(result.matches()).extracting(match -> match.ruleId())
                .containsExactly(3L, 1L, 2L);
        assertThat(result.effectivePrice()).isEqualByComparingTo("194.0");
    }

    // ------------------------------------------------------------------
    // Effective price sequence: percent -> amount -> override
    // ------------------------------------------------------------------

    @Test
    void actionsFoldIntoTheRunningPriceInPriorityOrder() {
        var result = evaluator.evaluate(List.of(
                rule(1, 1, "{\"attr\":\"product.brandId\",\"op\":\"gte\",\"value\":1}",
                        "{\"type\":\"PERCENT_OFF\",\"value\":10}", false),
                rule(2, 2, "{\"attr\":\"product.brandId\",\"op\":\"gte\",\"value\":1}",
                        "{\"type\":\"AMOUNT_OFF\",\"value\":50}", false),
                rule(3, 3, "{\"attr\":\"product.brandId\",\"op\":\"gte\",\"value\":1}",
                        "{\"type\":\"PRICE_OVERRIDE\",\"value\":99.5}", false)),
                context());

        assertThat(result.basePrice()).isEqualByComparingTo("200.00");
        assertThat(result.effectivePrice()).isEqualByComparingTo("99.5");
        assertThat(result.matches()).extracting(
                        match -> match.actionType(),
                        match -> match.priceBefore(),
                        match -> match.priceAfter())
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("PERCENT_OFF", bd("200.00"), bd("180.0000")),
                        org.assertj.core.groups.Tuple.tuple("AMOUNT_OFF", bd("180.0000"), bd("130.0000")),
                        org.assertj.core.groups.Tuple.tuple("PRICE_OVERRIDE", bd("130.0000"), bd("99.5")));
    }

    @Test
    void amountOffNeverDropsThePriceBelowZero() {
        var result = evaluator.evaluate(List.of(
                rule(1, 1, "{\"attr\":\"product.brandId\",\"op\":\"gte\",\"value\":1}",
                        "{\"type\":\"AMOUNT_OFF\",\"value\":5000}", false)),
                context());

        assertThat(result.effectivePrice()).isEqualByComparingTo("0");
    }

    @Test
    void invalidStoredConditionSurfacesAsInvalidRule() {
        assertThatThrownBy(() -> evaluator.evaluate(List.of(
                rule(1, 1, "{\"attr\":\"nope.unknown\",\"op\":\"eq\",\"value\":1}",
                        "{\"type\":\"AMOUNT_OFF\",\"value\":1}", false)),
                context()))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class);
    }

    private static BigDecimal bd(String value) {
        return new BigDecimal(value);
    }
}
