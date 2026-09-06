package com.none.erp.pricing.rules.domain.model;

import java.time.OffsetDateTime;

/**
 * One persisted pricing rule: a declarative condition matched against an
 * evaluation context and an action applied when the condition matches.
 *
 * <p><b>Condition grammar ({@code condition_json}, JSONB):</b> a condition is
 * either a group or a leaf.</p>
 * <pre>
 * group  := {"all": [cond, ...]} | {"any": [cond, ...]}
 * cond   := group | leaf
 * leaf   := {"attr": name, "op": op, "value": v}            // eq, neq, gt, gte, lt, lte
 *         | {"attr": name, "op": "in"|"notin", "values": [v, ...]}
 *         | {"attr": name, "op": "between", "value": [a, b]}
 * </pre>
 *
 * <p>Supported attributes (unknown attributes and operators are rejected at
 * write time with a 400 that names the offending path):</p>
 * <ul>
 *   <li>{@code product.categoryId} (number), {@code product.brandId} (number),
 *       {@code product.mrp} (number)</li>
 *   <li>{@code line.quantity} (number), {@code line.amount} (number)</li>
 *   <li>{@code customer.customerGroupId} (number)</li>
 *   <li>{@code store.stateCode} (string, e.g. "KA")</li>
 * </ul>
 *
 * <p>Ordering operators ({@code gt}, {@code gte}, {@code lt}, {@code lte},
 * {@code between}) are restricted to numeric attributes. Any condition whose
 * attribute is unavailable (its context section is null or the value is null)
 * evaluates to {@code false} rather than throwing.</p>
 *
 * <p><b>Action grammar ({@code action_json}, JSONB):</b></p>
 * <pre>
 * action := {"type": "PERCENT_OFF",    "value": 10}    // 0..100, price * (1 - value/100)
 *         | {"type": "AMOUNT_OFF",     "value": 50}    // >= 0, subtracted from the running price
 *         | {"type": "PRICE_OVERRIDE", "value": 99.5}  // > 0, replaces the running price
 *         | {"type": "BUNDLE_PRICE",   "value": 199}   // >= 0, replaces the running price
 * </pre>
 *
 * <p>Lower {@code priority} runs first. When a matching rule carries
 * {@code stop_on_match}, rules after it (in priority order) are skipped for that
 * evaluation. {@code start_at}/{@code end_at} bound an inclusive validity window
 * (a rule applies when {@code start_at <= at <= end_at}); either bound may be
 * null (open-ended). {@code version} is the optimistic-lock counter surfaced as
 * 409 on concurrent modification.</p>
 */
public record RuleDefinition(
        Long id,
        Long organizationId,
        String name,
        int priority,
        String status,
        OffsetDateTime startAt,
        OffsetDateTime endAt,
        String conditionJson,
        String actionJson,
        boolean stopOnMatch,
        Long version,
        Long createdBy,
        Long updatedBy,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt) {

    public static final String STATUS_ACTIVE = "ACTIVE";
    public static final String STATUS_INACTIVE = "INACTIVE";

    public boolean isActive() {
        return STATUS_ACTIVE.equals(status);
    }
}
