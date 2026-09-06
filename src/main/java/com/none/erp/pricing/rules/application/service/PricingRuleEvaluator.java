package com.none.erp.pricing.rules.application.service;

import com.none.erp.pricing.rules.domain.model.PricingAction;
import com.none.erp.pricing.rules.domain.model.PricingEvaluationContext;
import com.none.erp.pricing.rules.domain.model.RuleDefinition;
import com.none.erp.pricing.rules.domain.model.RuleDsl;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Pure, dependency-free rules evaluator: given candidate rules and an
 * {@link PricingEvaluationContext}, walks the rules in priority order (lower
 * priority value first, then id for determinism), evaluates each condition and
 * folds each matching action into the running effective price. Honors
 * {@code stop_on_match}: once a matching rule carries the flag, rules after it
 * are skipped.
 *
 * <p>Conditions whose attribute is unavailable in the context do not match
 * (see {@link PricingEvaluationContext}). The base price for the sequence is
 * the product MRP when present, else the per-unit line amount (line amount /
 * quantity), else the raw line amount, else zero.</p>
 */
@Component
public class PricingRuleEvaluator {

    /** One applied rule with its effect on the running price. */
    public record RuleMatch(
            Long ruleId,
            String ruleName,
            int priority,
            String actionType,
            BigDecimal actionValue,
            BigDecimal priceBefore,
            BigDecimal priceAfter) {
    }

    public record EvaluationResult(
            BigDecimal basePrice,
            BigDecimal effectivePrice,
            List<RuleMatch> matches) {
    }

    public EvaluationResult evaluate(List<RuleDefinition> rules, PricingEvaluationContext context) {
        List<RuleDefinition> ordered = rules.stream()
                .sorted(Comparator.comparingInt(RuleDefinition::priority)
                        .thenComparing(rule -> rule.id() == null ? Long.MAX_VALUE : rule.id()))
                .toList();
        BigDecimal base = basePrice(context);
        BigDecimal running = base;
        List<RuleMatch> matches = new ArrayList<>();
        for (RuleDefinition rule : ordered) {
            if (!RuleDsl.parseCondition(rule.conditionJson(), "condition_json").matches(context)) {
                continue;
            }
            PricingAction action = RuleDsl.parseAction(rule.actionJson(), "action_json");
            BigDecimal before = running;
            running = action.applyTo(running);
            matches.add(new RuleMatch(
                    rule.id(), rule.name(), rule.priority(), action.type(), action.value(), before, running));
            if (rule.stopOnMatch()) {
                break;
            }
        }
        return new EvaluationResult(base, running, List.copyOf(matches));
    }

    private BigDecimal basePrice(PricingEvaluationContext context) {
        if (context.product() != null && context.product().mrp() != null) {
            return context.product().mrp();
        }
        if (context.line() != null && context.line().amount() != null) {
            BigDecimal quantity = context.line().quantity();
            if (quantity != null && quantity.signum() > 0) {
                return context.line().amount().divide(quantity, 4, RoundingMode.HALF_UP);
            }
            return context.line().amount();
        }
        return BigDecimal.ZERO;
    }
}
