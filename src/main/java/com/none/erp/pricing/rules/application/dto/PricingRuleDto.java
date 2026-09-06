package com.none.erp.pricing.rules.application.dto;

import com.none.erp.pricing.rules.domain.model.PricingEvaluationContext;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

/**
 * Request/response payloads for the pricing rules API. The condition and action
 * documents arrive as raw JSON strings and are validated against the DSL
 * grammar (see {@code RuleDefinition}) by the service at write time; validation
 * failures answer 400 with the offending JSON path.
 */
public final class PricingRuleDto {

    private PricingRuleDto() {
    }

    public record CreateRuleRequest(
            @NotBlank @Size(max = 120) String name,
            Integer priority,
            String status,
            OffsetDateTime startAt,
            OffsetDateTime endAt,
            @NotBlank String conditionJson,
            @NotBlank String actionJson,
            Boolean stopOnMatch) {
    }

    public record UpdateRuleRequest(
            @NotBlank @Size(max = 120) String name,
            Integer priority,
            String status,
            OffsetDateTime startAt,
            OffsetDateTime endAt,
            @NotBlank String conditionJson,
            @NotBlank String actionJson,
            Boolean stopOnMatch,
            @NotNull Long expectedVersion) {
    }

    public record UpdateStatusRequest(
            @NotBlank String status,
            Long expectedVersion) {
    }

    public record ReorderRequest(
            @NotNull List<Long> orderedIds,
            List<Long> expectedVersions) {
    }

    /**
     * Preview request. When {@code ruleIds} is null/empty, all ACTIVE rules
     * inside their validity window are evaluated; when {@code context} is null,
     * a representative sample context is used so the DSL is demo-able.
     */
    public record PreviewRequest(
            List<Long> ruleIds,
            PricingEvaluationContext context) {
    }

    public record RuleResponse(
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
            OffsetDateTime createdAt,
            OffsetDateTime updatedAt) {
    }

    /** One applied rule in the preview's effective price sequence. */
    public record MatchedRule(
            Long ruleId,
            String ruleName,
            int priority,
            String actionType,
            BigDecimal actionValue,
            BigDecimal priceBefore,
            BigDecimal priceAfter) {
    }

    public record PreviewResponse(
            BigDecimal basePrice,
            BigDecimal effectivePrice,
            List<MatchedRule> matches) {
    }
}
