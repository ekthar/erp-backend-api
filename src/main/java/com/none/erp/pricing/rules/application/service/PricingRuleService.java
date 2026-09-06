package com.none.erp.pricing.rules.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.pricing.rules.application.dto.PricingRuleDto;
import com.none.erp.pricing.rules.domain.exception.PricingRuleExceptions;
import com.none.erp.pricing.rules.domain.model.PricingEvaluationContext;
import com.none.erp.pricing.rules.domain.model.RuleDefinition;
import com.none.erp.pricing.rules.domain.model.RuleDsl;
import com.none.erp.pricing.rules.domain.repository.PricingRuleRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.domain.type.ActionType;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.validator.PageRequestValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * CRUD, activation and priority management for pricing rules. The condition and
 * action JSON are parsed/validated against the DSL grammar on every write
 * (400 with a precise path on failure); mutations are optimistic-lock guarded
 * and answer 409 on concurrent modification. Reordering happens in a single
 * transaction, assigning priorities 0..n-1 in the order the ids are supplied.
 */
@Service
public class PricingRuleService {

    private final PricingRuleRepository repository;
    private final PricingRuleEvaluator evaluator;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;

    public PricingRuleService(PricingRuleRepository repository,
                              PricingRuleEvaluator evaluator,
                              AuditLogWriter auditLogWriter,
                              ObjectMapper objectMapper) {
        this.repository = repository;
        this.evaluator = evaluator;
        this.auditLogWriter = auditLogWriter;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public PricingRuleDto.RuleResponse create(PricingRuleDto.CreateRuleRequest request) {
        Long organizationId = organizationId();
        RuleDefinition parsed = parse(request.name(), request.priority(), request.status(),
                request.startAt(), request.endAt(), request.conditionJson(), request.actionJson(),
                request.stopOnMatch());
        validateWindow(parsed.startAt(), parsed.endAt());

        RuleDefinition saved = repository.create(new RuleDefinition(
                null,
                organizationId,
                parsed.name(),
                parsed.priority(),
                parsed.status(),
                parsed.startAt(),
                parsed.endAt(),
                parsed.conditionJson(),
                parsed.actionJson(),
                parsed.stopOnMatch(),
                0L,
                currentUserId(),
                currentUserId(),
                null,
                null));
        auditLogWriter.write(organizationId, currentUserId(), "PRICING_RULE", saved.id(),
                ActionType.CREATE.name(), null, audit(saved));
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public PricingRuleDto.RuleResponse get(Long id) {
        return toResponse(load(effectiveOrganizationId(), id));
    }

    @Transactional(readOnly = true)
    public PageResponse<PricingRuleDto.RuleResponse> list(int page, int size) {
        PageRequestValidator.validate(page, size);
        Long organizationId = effectiveOrganizationId();
        return PageResponse.of(
                repository.findAll(organizationId, size, page * size).stream()
                        .map(this::toResponse)
                        .toList(),
                page,
                size,
                repository.count(organizationId));
    }

    @Transactional
    public PricingRuleDto.RuleResponse update(Long id, PricingRuleDto.UpdateRuleRequest request) {
        Long organizationId = organizationId();
        RuleDefinition existing = load(organizationId, id);
        RuleDefinition parsed = parse(request.name(), request.priority(), request.status(),
                request.startAt(), request.endAt(), request.conditionJson(), request.actionJson(),
                request.stopOnMatch());
        validateWindow(parsed.startAt(), parsed.endAt());

        RuleDefinition changed = new RuleDefinition(
                existing.id(),
                existing.organizationId(),
                parsed.name(),
                parsed.priority(),
                parsed.status(),
                parsed.startAt(),
                parsed.endAt(),
                parsed.conditionJson(),
                parsed.actionJson(),
                parsed.stopOnMatch(),
                existing.version(),
                existing.createdBy(),
                currentUserId(),
                existing.createdAt(),
                existing.updatedAt());
        RuleDefinition saved = repository.update(changed, request.expectedVersion())
                .orElseThrow(() -> new PricingRuleExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "PRICING_RULE", id,
                ActionType.UPDATE.name(), audit(existing), audit(saved));
        return toResponse(saved);
    }

    @Transactional
    public void delete(Long id) {
        Long organizationId = organizationId();
        RuleDefinition existing = load(organizationId, id);
        if (!repository.delete(organizationId, id)) {
            throw new PricingRuleExceptions.NotFound(id);
        }
        auditLogWriter.write(organizationId, currentUserId(), "PRICING_RULE", id,
                ActionType.DELETE.name(), audit(existing), null);
    }

    @Transactional
    public PricingRuleDto.RuleResponse updateStatus(Long id, PricingRuleDto.UpdateStatusRequest request) {
        Long organizationId = organizationId();
        String status = normalizeStatus(request.status());
        RuleDefinition existing = load(organizationId, id);
        RuleDefinition saved = repository.updateStatus(organizationId, id, status, request.expectedVersion())
                .orElseThrow(() -> new PricingRuleExceptions.VersionConflict(id));
        auditLogWriter.write(organizationId, currentUserId(), "PRICING_RULE", id,
                ActionType.UPDATE.name(), audit(existing), audit(saved));
        return toResponse(saved);
    }

    /**
     * Assigns priorities 0..n-1 in the order the ids are supplied, inside one
     * transaction. When {@code expectedVersions} is supplied (parallel to
     * {@code orderedIds}) every position update is version-checked and any
     * mismatch answers 409.
     */
    @Transactional
    public List<PricingRuleDto.RuleResponse> reorder(PricingRuleDto.ReorderRequest request) {
        Long organizationId = organizationId();
        List<Long> orderedIds = request.orderedIds();
        if (orderedIds == null || orderedIds.isEmpty()) {
            throw new PricingRuleExceptions.InvalidRule("orderedIds must not be empty");
        }
        if (new HashSet<>(orderedIds).size() != orderedIds.size()) {
            throw new PricingRuleExceptions.InvalidRule("orderedIds must not contain duplicates");
        }
        List<Long> expectedVersions = request.expectedVersions();
        if (expectedVersions != null && expectedVersions.size() != orderedIds.size()) {
            throw new PricingRuleExceptions.InvalidRule(
                    "expectedVersions must have the same length as orderedIds");
        }
        for (int position = 0; position < orderedIds.size(); position++) {
            Long id = orderedIds.get(position);
            Long expectedVersion = expectedVersions == null ? null : expectedVersions.get(position);
            if (repository.updatePriority(organizationId, id, position, expectedVersion) == 0) {
                if (repository.findById(organizationId, id).isEmpty()) {
                    throw new PricingRuleExceptions.NotFound(id);
                }
                throw new PricingRuleExceptions.VersionConflict(id);
            }
        }
        return repository.findByIds(organizationId, orderedIds).stream()
                .map(this::toResponse)
                .toList();
    }

    /**
     * Evaluates rules against a context and returns who matched plus the
     * effective price sequence. Without explicit {@code ruleIds} all ACTIVE
     * rules within their validity window are evaluated; without a context a
     * representative sample context is used.
     */
    @Transactional(readOnly = true)
    public PricingRuleDto.PreviewResponse preview(PricingRuleDto.PreviewRequest request) {
        Long organizationId = effectiveOrganizationId();
        List<Long> ruleIds = request == null ? null : request.ruleIds();
        PricingEvaluationContext context =
                request == null || request.context() == null
                        ? PricingEvaluationContext.sample()
                        : request.context();

        List<RuleDefinition> rules;
        if (ruleIds == null || ruleIds.isEmpty()) {
            rules = repository.findCandidates(organizationId, OffsetDateTime.now());
        } else {
            rules = repository.findByIds(organizationId, ruleIds);
            Set<Long> found = new HashSet<>(rules.stream().map(RuleDefinition::id).toList());
            ruleIds.stream()
                    .filter(id -> !found.contains(id))
                    .findFirst()
                    .ifPresent(id -> {
                        throw new PricingRuleExceptions.NotFound(id);
                    });
        }

        PricingRuleEvaluator.EvaluationResult result = evaluator.evaluate(rules, context);
        return new PricingRuleDto.PreviewResponse(
                result.basePrice(),
                result.effectivePrice(),
                result.matches().stream()
                        .map(match -> new PricingRuleDto.MatchedRule(
                                match.ruleId(),
                                match.ruleName(),
                                match.priority(),
                                match.actionType(),
                                match.actionValue(),
                                match.priceBefore(),
                                match.priceAfter()))
                        .toList());
    }

    private RuleDefinition parse(String name, Integer priority, String status,
                                 OffsetDateTime startAt, OffsetDateTime endAt,
                                 String conditionJson, String actionJson, Boolean stopOnMatch) {
        if (name == null || name.isBlank()) {
            throw new PricingRuleExceptions.InvalidRule("name must not be blank");
        }
        // Write-time validation of the DSL: throws InvalidRule (400) with the
        // offending JSON path on the first problem found.
        RuleDsl.parseCondition(conditionJson, "condition_json");
        RuleDsl.parseAction(actionJson, "action_json");
        return new RuleDefinition(
                null,
                null,
                name.trim(),
                priority == null ? 100 : priority,
                normalizeStatus(status == null ? RuleDefinition.STATUS_ACTIVE : status),
                startAt,
                endAt,
                conditionJson,
                actionJson,
                stopOnMatch != null && stopOnMatch,
                null,
                null,
                null,
                null,
                null);
    }

    private void validateWindow(OffsetDateTime startAt, OffsetDateTime endAt) {
        if (startAt != null && endAt != null && !endAt.isAfter(startAt)) {
            throw new PricingRuleExceptions.InvalidRule("endAt must be after startAt");
        }
    }

    private String normalizeStatus(String status) {
        String normalized = status == null ? null : status.trim().toUpperCase(Locale.ROOT);
        if (!RuleDefinition.STATUS_ACTIVE.equals(normalized)
                && !RuleDefinition.STATUS_INACTIVE.equals(normalized)) {
            throw new PricingRuleExceptions.InvalidRule(
                    "status must be one of [" + RuleDefinition.STATUS_ACTIVE + ", "
                            + RuleDefinition.STATUS_INACTIVE + "]");
        }
        return normalized;
    }

    private RuleDefinition load(Long organizationId, Long id) {
        return repository.findById(organizationId, id)
                .orElseThrow(() -> new PricingRuleExceptions.NotFound(id));
    }

    private PricingRuleDto.RuleResponse toResponse(RuleDefinition rule) {
        return new PricingRuleDto.RuleResponse(
                rule.id(),
                rule.organizationId(),
                rule.name(),
                rule.priority(),
                rule.status(),
                rule.startAt(),
                rule.endAt(),
                rule.conditionJson(),
                rule.actionJson(),
                rule.stopOnMatch(),
                rule.version(),
                rule.createdAt(),
                rule.updatedAt());
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private Long effectiveOrganizationId() {
        return CurrentUserContext.getEffectiveOrganizationId();
    }

    private Long currentUserId() {
        return CurrentUserContext.getCurrentUserId().orElse(null);
    }

    private String audit(RuleDefinition rule) {
        try {
            return objectMapper.writeValueAsString(toResponse(rule));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialize pricing rule audit snapshot", e);
        }
    }
}
