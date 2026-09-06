package com.none.erp.pricing.rules.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.pricing.rules.application.dto.PricingRuleDto;
import com.none.erp.pricing.rules.domain.exception.PricingRuleExceptions;
import com.none.erp.pricing.rules.domain.model.PricingEvaluationContext;
import com.none.erp.pricing.rules.domain.model.RuleDefinition;
import com.none.erp.pricing.rules.domain.repository.PricingRuleRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PricingRuleServiceTest {

    private static final String CATEGORY_10 =
            "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":10}";
    // Matches the sample context used by preview (product.categoryId = 1).
    private static final String CATEGORY_MATCHES_SAMPLE =
            "{\"attr\":\"product.categoryId\",\"op\":\"eq\",\"value\":1}";
    private static final String PERCENT_10 = "{\"type\":\"PERCENT_OFF\",\"value\":10}";
    private static final String AMOUNT_25 = "{\"type\":\"AMOUNT_OFF\",\"value\":25}";

    @Mock
    private PricingRuleRepository repository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private PricingRuleService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new PricingRuleService(repository, new PricingRuleEvaluator(),
                auditLogWriter, new ObjectMapper().registerModule(new JavaTimeModule()));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    private static RuleDefinition persisted(long id, long version, int priority,
                                            String conditionJson, String actionJson,
                                            boolean stopOnMatch) {
        return new RuleDefinition(id, 42L, "rule-" + id, priority, "ACTIVE",
                null, null, conditionJson, actionJson, stopOnMatch, version,
                7L, 7L, null, null);
    }

    private static PricingRuleDto.CreateRuleRequest createRequest(
            String conditionJson, String actionJson) {
        return new PricingRuleDto.CreateRuleRequest(
                " Monsoon sale ", 10, "active", null, null,
                conditionJson, actionJson, null);
    }

    // ------------------------------------------------------------------
    // Write-time DSL validation
    // ------------------------------------------------------------------

    @Test
    void createRejectsUnknownOperatorBeforeTouchingTheRepository() {
        assertThatThrownBy(() -> service.create(createRequest(
                "{\"attr\":\"line.quantity\",\"op\":\"near\",\"value\":3}", PERCENT_10)))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("condition_json.op")
                .hasMessageContaining("unknown operator 'near'");
        verifyNoInteractions(repository);
    }

    @Test
    void createRejectsUnknownAttributeBeforeTouchingTheRepository() {
        assertThatThrownBy(() -> service.create(createRequest(
                "{\"attr\":\"product.sku\",\"op\":\"eq\",\"value\":1}", PERCENT_10)))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("condition_json.attr")
                .hasMessageContaining("unknown attribute 'product.sku'");
        verifyNoInteractions(repository);
    }

    @Test
    void createRejectsInvalidActionValue() {
        assertThatThrownBy(() -> service.create(createRequest(CATEGORY_10,
                "{\"type\":\"PERCENT_OFF\",\"value\":150}")))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("action_json.value")
                .hasMessageContaining("between 0 and 100");
        verifyNoInteractions(repository);
    }

    @Test
    void createNormalizesNameStatusAndDefaults() {
        when(repository.create(any(RuleDefinition.class)))
                .thenAnswer(invocation -> {
                    RuleDefinition rule = invocation.getArgument(0);
                    return new RuleDefinition(1L, rule.organizationId(), rule.name(),
                            rule.priority(), rule.status(), rule.startAt(), rule.endAt(),
                            rule.conditionJson(), rule.actionJson(), rule.stopOnMatch(),
                            0L, 7L, 7L, null, null);
                });

        PricingRuleDto.RuleResponse response = service.create(createRequest(CATEGORY_10, PERCENT_10));

        assertThat(response.id()).isEqualTo(1L);
        assertThat(response.name()).isEqualTo("Monsoon sale");
        assertThat(response.status()).isEqualTo("ACTIVE");
        assertThat(response.priority()).isEqualTo(10);
        assertThat(response.stopOnMatch()).isFalse();
        assertThat(response.version()).isZero();
    }

    @Test
    void createRejectsInvertedValidityWindow() {
        var start = java.time.OffsetDateTime.now().plusDays(2);
        var end = java.time.OffsetDateTime.now().plusDays(1);

        assertThatThrownBy(() -> service.create(new PricingRuleDto.CreateRuleRequest(
                "Broken window", null, null, start, end, CATEGORY_10, PERCENT_10, null)))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("endAt must be after startAt");
        verifyNoInteractions(repository);
    }

    // ------------------------------------------------------------------
    // Optimistic locking
    // ------------------------------------------------------------------

    @Test
    void updateAnswersVersionConflictWhenTheRowChangedConcurrently() {
        RuleDefinition existing = persisted(1L, 3L, 100, CATEGORY_10, PERCENT_10, false);
        when(repository.findById(42L, 1L)).thenReturn(Optional.of(existing));
        when(repository.update(any(RuleDefinition.class), eq(3L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(1L, new PricingRuleDto.UpdateRuleRequest(
                "Renamed", 50, "ACTIVE", null, null, CATEGORY_10, AMOUNT_25, false, 3L)))
                .isInstanceOf(PricingRuleExceptions.VersionConflict.class)
                .hasMessageContaining("1");
    }

    @Test
    void updateSavesTheParsedRuleAndReturnsTheBumpedVersion() {
        RuleDefinition existing = persisted(1L, 3L, 100, CATEGORY_10, PERCENT_10, false);
        when(repository.findById(42L, 1L)).thenReturn(Optional.of(existing));
        when(repository.update(any(RuleDefinition.class), eq(3L)))
                .thenAnswer(invocation -> {
                    RuleDefinition rule = invocation.getArgument(0);
                    return Optional.of(new RuleDefinition(rule.id(), rule.organizationId(),
                            rule.name(), rule.priority(), rule.status(), rule.startAt(),
                            rule.endAt(), rule.conditionJson(), rule.actionJson(),
                            rule.stopOnMatch(), 4L, 7L, 7L, null, null));
                });

        PricingRuleDto.RuleResponse response = service.update(1L, new PricingRuleDto.UpdateRuleRequest(
                "Renamed", 50, "INACTIVE", null, null, CATEGORY_10, AMOUNT_25, true, 3L));

        assertThat(response.version()).isEqualTo(4L);
        assertThat(response.name()).isEqualTo("Renamed");
        assertThat(response.status()).isEqualTo("INACTIVE");
        assertThat(response.stopOnMatch()).isTrue();
    }

    @Test
    void updateRejectsInvalidStatus() {
        assertThatThrownBy(() -> service.updateStatus(1L, new PricingRuleDto.UpdateStatusRequest(
                "PAUSED", null)))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("status must be one of");
        verifyNoInteractions(repository);
    }

    @Test
    void activateAnswersVersionConflictWhenTheRowChangedConcurrently() {
        when(repository.findById(42L, 1L))
                .thenReturn(Optional.of(persisted(1L, 2L, 100, CATEGORY_10, PERCENT_10, false)));
        when(repository.updateStatus(42L, 1L, "ACTIVE", 2L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateStatus(1L,
                new PricingRuleDto.UpdateStatusRequest("ACTIVE", 2L)))
                .isInstanceOf(PricingRuleExceptions.VersionConflict.class);
    }

    // ------------------------------------------------------------------
    // Priority reorder (single transaction, version-checked)
    // ------------------------------------------------------------------

    @Test
    void reorderAssignsPrioritiesInSuppliedOrder() {
        when(repository.updatePriority(42L, 5L, 0, 3L)).thenReturn(1);
        when(repository.updatePriority(42L, 9L, 1, 7L)).thenReturn(1);
        when(repository.findByIds(42L, List.of(5L, 9L))).thenReturn(List.of(
                persisted(5L, 4L, 0, CATEGORY_10, PERCENT_10, false),
                persisted(9L, 8L, 1, CATEGORY_10, AMOUNT_25, false)));

        List<PricingRuleDto.RuleResponse> response = service.reorder(
                new PricingRuleDto.ReorderRequest(List.of(5L, 9L), List.of(3L, 7L)));

        assertThat(response).extracting(PricingRuleDto.RuleResponse::id)
                .containsExactly(5L, 9L);
        verify(repository).updatePriority(42L, 5L, 0, 3L);
        verify(repository).updatePriority(42L, 9L, 1, 7L);
    }

    @Test
    void reorderRejectsDuplicateAndEmptyIdLists() {
        assertThatThrownBy(() -> service.reorder(
                new PricingRuleDto.ReorderRequest(List.of(5L, 5L), null)))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("duplicates");
        assertThatThrownBy(() -> service.reorder(
                new PricingRuleDto.ReorderRequest(List.of(), null)))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("must not be empty");
        assertThatThrownBy(() -> service.reorder(
                new PricingRuleDto.ReorderRequest(List.of(5L), List.of(1L, 2L))))
                .isInstanceOf(PricingRuleExceptions.InvalidRule.class)
                .hasMessageContaining("same length");
        verifyNoInteractions(repository);
    }

    @Test
    void reorderAnswersNotFoundForUnknownRule() {
        when(repository.updatePriority(eq(42L), eq(5L), eq(0), isNull())).thenReturn(0);
        when(repository.findById(42L, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.reorder(
                new PricingRuleDto.ReorderRequest(List.of(5L), null)))
                .isInstanceOf(PricingRuleExceptions.NotFound.class);
    }

    @Test
    void reorderAnswersVersionConflictOnStaleExpectedVersion() {
        when(repository.updatePriority(42L, 5L, 0, 1L)).thenReturn(0);
        when(repository.findById(42L, 5L))
                .thenReturn(Optional.of(persisted(5L, 9L, 100, CATEGORY_10, PERCENT_10, false)));

        assertThatThrownBy(() -> service.reorder(
                new PricingRuleDto.ReorderRequest(List.of(5L), List.of(1L))))
                .isInstanceOf(PricingRuleExceptions.VersionConflict.class);
    }

    // ------------------------------------------------------------------
    // Preview flow
    // ------------------------------------------------------------------

    @Test
    void previewEvaluatesActiveCandidatesAndBuildsThePriceSequence() {
        when(repository.findCandidates(eq(42L), any())).thenReturn(List.of(
                persisted(1L, 0L, 10, CATEGORY_MATCHES_SAMPLE, PERCENT_10, false),
                persisted(2L, 0L, 20, CATEGORY_MATCHES_SAMPLE, AMOUNT_25, false),
                persisted(3L, 0L, 30, CATEGORY_10, PERCENT_10, false)));

        PricingRuleDto.PreviewResponse response = service.preview(
                new PricingRuleDto.PreviewRequest(null, null));

        assertThat(response.basePrice()).isEqualByComparingTo("100.00");
        assertThat(response.effectivePrice()).isEqualByComparingTo("65.0");
        assertThat(response.matches()).extracting(PricingRuleDto.MatchedRule::ruleId)
                .containsExactly(1L, 2L);
        assertThat(response.matches()).extracting(PricingRuleDto.MatchedRule::priceAfter)
                .containsExactly(
                        new BigDecimal("90.0000"),
                        new BigDecimal("65.0000"));
    }

    @Test
    void previewWithExplicitIdsAnswersNotFoundForMissingRules() {
        when(repository.findByIds(42L, List.of(1L, 404L)))
                .thenReturn(List.of(persisted(1L, 0L, 100, CATEGORY_10, PERCENT_10, false)));

        assertThatThrownBy(() -> service.preview(
                new PricingRuleDto.PreviewRequest(List.of(1L, 404L), null)))
                .isInstanceOf(PricingRuleExceptions.NotFound.class)
                .hasMessageContaining("404");
    }

    @Test
    void previewHonorsACallerSuppliedContext() {
        when(repository.findByIds(eq(42L), anyList()))
                .thenReturn(List.of(persisted(
                        1L, 0L, 10,
                        "{\"attr\":\"store.stateCode\",\"op\":\"eq\",\"value\":\"MH\"}",
                        AMOUNT_25, false)));

        PricingRuleDto.PreviewResponse response = service.preview(new PricingRuleDto.PreviewRequest(
                List.of(1L),
                new PricingEvaluationContext(
                        new PricingEvaluationContext.Product(1L, 1L, new BigDecimal("50.00")),
                        new PricingEvaluationContext.Line(BigDecimal.ONE, new BigDecimal("50.00")),
                        null,
                        new PricingEvaluationContext.Store("MH"))));

        assertThat(response.effectivePrice()).isEqualByComparingTo("25.0");
    }

    @Test
    void previewAnswersNotFoundWhenCallerSuppliesOnlyUnknownIds() {
        when(repository.findByIds(eq(42L), anyList())).thenReturn(List.of());

        assertThatThrownBy(() -> service.preview(
                new PricingRuleDto.PreviewRequest(List.of(404L), null)))
                .isInstanceOf(PricingRuleExceptions.NotFound.class);
    }

    // ------------------------------------------------------------------
    // Reads
    // ------------------------------------------------------------------

    @Test
    void listValidatesPaging() {
        assertThatThrownBy(() -> service.list(-1, 10))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.list(0, 0))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void getAnswersNotFoundForUnknownRule() {
        when(repository.findById(anyLong(), eq(404L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(404L))
                .isInstanceOf(PricingRuleExceptions.NotFound.class);
    }
}
