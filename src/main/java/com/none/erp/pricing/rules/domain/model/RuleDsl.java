package com.none.erp.pricing.rules.domain.model;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.pricing.rules.domain.exception.PricingRuleExceptions;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Parser and validator for the pricing rule condition/action JSON DSL (see
 * {@link RuleDefinition} for the grammar). Every failure is raised as a
 * {@link PricingRuleExceptions.InvalidRule} carrying the exact JSON path of the
 * offending node, so write-time validation can answer 400 with a precise error.
 */
public final class RuleDsl {

    private RuleDsl() {
    }

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private enum AttrType {
        NUMBER,
        STRING
    }

    private static final Map<String, AttrType> ATTRIBUTES = Map.of(
            "product.categoryId", AttrType.NUMBER,
            "product.brandId", AttrType.NUMBER,
            "product.mrp", AttrType.NUMBER,
            "line.quantity", AttrType.NUMBER,
            "line.amount", AttrType.NUMBER,
            "customer.customerGroupId", AttrType.NUMBER,
            "store.stateCode", AttrType.STRING);

    private static final Set<String> ORDERING_OPS =
            Set.of("GT", "GTE", "LT", "LTE", "BETWEEN");

    private static final Set<String> OPS = Set.of(
            "EQ", "NEQ", "IN", "NOTIN", "GT", "GTE", "LT", "LTE", "BETWEEN");

    /**
     * Parses a condition document. Accepts a leaf at the top level as well as
     * nested all/any groups of arbitrary depth.
     *
     * @param json the raw {@code condition_json}
     * @param path field name used in error messages (e.g. "condition_json")
     */
    public static RuleCondition parseCondition(String json, String path) {
        if (json == null || json.isBlank()) {
            throw new PricingRuleExceptions.InvalidRule(path + " must not be blank");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (Exception e) {
            throw new PricingRuleExceptions.InvalidRule(path + " is not valid JSON: " + e.getMessage());
        }
        return parseConditionNode(root, path);
    }

    /**
     * Parses an action document ({@code action_json}), enforcing the per-type
     * value bounds: PERCENT_OFF within 0..100, PRICE_OVERRIDE strictly positive,
     * AMOUNT_OFF and BUNDLE_PRICE non-negative.
     */
    public static PricingAction parseAction(String json, String path) {
        if (json == null || json.isBlank()) {
            throw new PricingRuleExceptions.InvalidRule(path + " must not be blank");
        }
        JsonNode root;
        try {
            root = MAPPER.readTree(json);
        } catch (Exception e) {
            throw new PricingRuleExceptions.InvalidRule(path + " is not valid JSON: " + e.getMessage());
        }
        if (root == null || !root.isObject()) {
            throw new PricingRuleExceptions.InvalidRule(path + " must be a JSON object");
        }
        JsonNode typeNode = root.get("type");
        if (typeNode == null || !typeNode.isTextual() || typeNode.textValue().isBlank()) {
            throw new PricingRuleExceptions.InvalidRule(path + ".type must be a non-blank string");
        }
        String type = typeNode.textValue().trim().toUpperCase(Locale.ROOT);
        if (!PricingAction.TYPES.contains(type)) {
            throw new PricingRuleExceptions.InvalidRule(
                    path + ".type: unknown action type '" + typeNode.textValue()
                            + "' (supported: " + PricingAction.TYPES + ")");
        }
        JsonNode valueNode = root.get("value");
        if (valueNode == null || !valueNode.isNumber()) {
            throw new PricingRuleExceptions.InvalidRule(
                    path + ".value must be a number for action type " + type);
        }
        BigDecimal value = valueNode.decimalValue();
        switch (type) {
            case PricingAction.PERCENT_OFF -> {
                if (value.signum() < 0 || value.compareTo(BigDecimal.valueOf(100)) > 0) {
                    throw new PricingRuleExceptions.InvalidRule(
                            path + ".value must be between 0 and 100 for PERCENT_OFF");
                }
            }
            case PricingAction.PRICE_OVERRIDE -> {
                if (value.signum() <= 0) {
                    throw new PricingRuleExceptions.InvalidRule(
                            path + ".value must be greater than zero for PRICE_OVERRIDE");
                }
            }
            default -> {
                if (value.signum() < 0) {
                    throw new PricingRuleExceptions.InvalidRule(
                            path + ".value must be non-negative for " + type);
                }
            }
        }
        return new PricingAction(type, value);
    }

    private static RuleCondition parseConditionNode(JsonNode node, String path) {
        if (node == null || !node.isObject()) {
            throw new PricingRuleExceptions.InvalidRule(path + " must be a JSON object");
        }
        boolean hasAll = node.has("all");
        boolean hasAny = node.has("any");
        if (hasAll && hasAny) {
            throw new PricingRuleExceptions.InvalidRule(
                    path + " must not contain both 'all' and 'any'");
        }
        if (!hasAll && !hasAny) {
            return parseLeaf(node, path);
        }
        String key = hasAll ? "all" : "any";
        JsonNode children = node.get(key);
        if (!children.isArray() || children.isEmpty()) {
            throw new PricingRuleExceptions.InvalidRule(
                    path + "." + key + " must be a non-empty array of conditions");
        }
        List<RuleCondition> parsed = new ArrayList<>(children.size());
        for (int i = 0; i < children.size(); i++) {
            parsed.add(parseConditionNode(children.get(i), path + "." + key + "[" + i + "]"));
        }
        return hasAll ? new RuleCondition.All(parsed) : new RuleCondition.Any(parsed);
    }

    private static RuleCondition.Leaf parseLeaf(JsonNode node, String path) {
        for (String key : List.of("attr", "op")) {
            if (!node.has(key)) {
                throw new PricingRuleExceptions.InvalidRule(path + "." + key + " is required");
            }
        }
        JsonNode attrNode = node.get("attr");
        JsonNode opNode = node.get("op");
        if (!attrNode.isTextual() || attrNode.textValue().isBlank()) {
            throw new PricingRuleExceptions.InvalidRule(path + ".attr must be a non-blank string");
        }
        if (!opNode.isTextual() || opNode.textValue().isBlank()) {
            throw new PricingRuleExceptions.InvalidRule(path + ".op must be a non-blank string");
        }
        String attr = attrNode.textValue().trim();
        String op = opNode.textValue().trim().toUpperCase(Locale.ROOT);

        AttrType attrType = ATTRIBUTES.get(attr);
        if (attrType == null) {
            throw new PricingRuleExceptions.InvalidRule(
                    path + ".attr: unknown attribute '" + attrNode.textValue()
                            + "' (supported: " + ATTRIBUTES.keySet() + ")");
        }
        if (!OPS.contains(op)) {
            throw new PricingRuleExceptions.InvalidRule(
                    path + ".op: unknown operator '" + opNode.textValue()
                            + "' (supported: " + OPS + ")");
        }
        RuleOp ruleOp = RuleOp.valueOf(op);
        if (ORDERING_OPS.contains(op) && attrType == AttrType.STRING) {
            throw new PricingRuleExceptions.InvalidRule(
                    path + ".op: operator '" + op.toLowerCase(Locale.ROOT)
                            + "' is not supported for string attribute '" + attr + "'");
        }

        return switch (ruleOp) {
            case IN, NOTIN -> {
                JsonNode values = node.get("values");
                if (values == null || !values.isArray() || values.isEmpty()) {
                    throw new PricingRuleExceptions.InvalidRule(
                            path + ".values must be a non-empty array for operator "
                                    + op.toLowerCase(Locale.ROOT));
                }
                yield new RuleCondition.Leaf(attr, ruleOp, null,
                        parseValueList(values, attrType, path + ".values"));
            }
            case BETWEEN -> {
                JsonNode value = node.get("value");
                if (value == null || !value.isArray() || value.size() != 2) {
                    throw new PricingRuleExceptions.InvalidRule(
                            path + ".value must be a two-element [low, high] array for between");
                }
                JsonNode low = value.get(0);
                JsonNode high = value.get(1);
                if (!isNumber(low) || !isNumber(high)) {
                    throw new PricingRuleExceptions.InvalidRule(
                            path + ".value: both bounds must be numbers for between");
                }
                if (low.decimalValue().compareTo(high.decimalValue()) > 0) {
                    throw new PricingRuleExceptions.InvalidRule(
                            path + ".value: between bounds are inverted (low > high)");
                }
                yield new RuleCondition.Leaf(attr, ruleOp, null,
                        List.of(low.decimalValue(), high.decimalValue()));
            }
            default -> {
                JsonNode value = node.get("value");
                if (value == null || value.isNull()) {
                    throw new PricingRuleExceptions.InvalidRule(
                            path + ".value is required for operator " + op.toLowerCase(Locale.ROOT));
                }
                yield new RuleCondition.Leaf(attr, ruleOp, parseValue(value, attrType,
                        path + ".value"), null);
            }
        };
    }

    private static List<Object> parseValueList(JsonNode values, AttrType type, String path) {
        List<Object> parsed = new ArrayList<>(values.size());
        for (int i = 0; i < values.size(); i++) {
            parsed.add(parseValue(values.get(i), type, path + "[" + i + "]"));
        }
        return parsed;
    }

    private static Object parseValue(JsonNode node, AttrType type, String path) {
        return switch (type) {
            case NUMBER -> {
                if (!isNumber(node)) {
                    throw new PricingRuleExceptions.InvalidRule(path + " must be a number");
                }
                yield node.decimalValue();
            }
            case STRING -> {
                if (!node.isTextual()) {
                    throw new PricingRuleExceptions.InvalidRule(path + " must be a string");
                }
                yield node.textValue();
            }
        };
    }

    private static boolean isNumber(JsonNode node) {
        return node != null && node.isNumber();
    }
}
