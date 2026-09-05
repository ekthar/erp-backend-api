package com.none.erp.pricing.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.pricing.application.dto.PromotionDto;
import com.none.erp.pricing.domain.model.PromotionModels.Promotion;
import com.none.erp.pricing.domain.model.PromotionModels.Rule;
import com.none.erp.pricing.domain.repository.PromotionRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;

import com.fasterxml.jackson.databind.SerializationFeature;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PromotionServiceTest {

    @Mock
    private PromotionRepository repository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private PromotionService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new PromotionService(repository, auditLogWriter, new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void createsNormalizedPromotion() {
        OffsetDateTime from = OffsetDateTime.now();
        OffsetDateTime to = from.plusDays(1);
        when(repository.codeExists(42L, "SAVE", null)).thenReturn(false);
        when(repository.create(any(Promotion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PromotionDto.PromotionResponse response = service.create(
                new PromotionDto.CreatePromotionRequest(
                        " save ",
                        "Save",
                        "PERCENTAGE",
                        1,
                        from,
                        to,
                        false,
                        "BEST_ONLY",
                        10L,
                        null,
                        List.of(),
                        List.of()));

        assertThat(response.code()).isEqualTo("SAVE");
        assertThat(response.promotionType()).isEqualTo("PERCENTAGE");
    }

    @Test
    void rejectsUnsupportedPromotionRule() {
        OffsetDateTime from = OffsetDateTime.now();
        OffsetDateTime to = from.plusDays(1);

        assertThatThrownBy(() -> service.create(new PromotionDto.CreatePromotionRequest(
                "BOGO",
                "Buy one",
                "BOGO",
                1,
                from,
                to,
                false,
                "BEST_ONLY",
                null,
                null,
                List.of(new PromotionDto.RuleRequest("BOGO", 1L, null, null, null, null)),
                List.of())))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Unsupported promotion rule type");
        verifyNoInteractions(repository);
    }

    @Test
    void rejectsNegativePriorityAndInvalidWindow() {
        OffsetDateTime from = OffsetDateTime.now();

        assertThatThrownBy(() -> service.create(new PromotionDto.CreatePromotionRequest(
                "SAVE",
                "Save",
                "PERCENTAGE",
                -1,
                from,
                from,
                false,
                "BEST_ONLY",
                null,
                null,
                null,
                null)))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("priority must be");
        verifyNoInteractions(repository);
    }

    @Test
    void createsStoreScopedPromotion() {
        OffsetDateTime from = OffsetDateTime.now();
        OffsetDateTime to = from.plusDays(1);
        when(repository.codeExists(42L, "STORE5", null)).thenReturn(false);
        when(repository.create(any(Promotion.class))).thenAnswer(invocation -> invocation.getArgument(0));

        PromotionDto.PromotionResponse response = service.create(
                new PromotionDto.CreatePromotionRequest(
                        "store5",
                        "Store offer",
                        "STORE_OFFER",
                        1,
                        from,
                        to,
                        true,
                        "BEST_ONLY",
                        null,
                        5L,
                        List.of(),
                        List.of()));

        assertThat(response.code()).isEqualTo("STORE5");
        assertThat(response.storeId()).isEqualTo(5L);
    }

    @Test
    void returnsBrandIdWhenLoadingBrandRule() {
        OffsetDateTime from = OffsetDateTime.now();
        Promotion promotion = new Promotion(
                9L,
                42L,
                null,
                "BRAND10",
                "Brand discount",
                "PERCENTAGE",
                1,
                from,
                from.plusDays(1),
                false,
                true,
                "BEST_ONLY",
                null,
                0L,
                0L,
                List.of(new Rule(
                        11L,
                        9L,
                        "BRAND",
                        null,
                        null,
                        77L,
                        null,
                        null,
                        null)),
                List.of());
        when(repository.findById(eq(42L), eq(9L))).thenReturn(Optional.of(promotion));

        PromotionDto.PromotionResponse response = service.get(9L);

        assertThat(response.rules()).singleElement()
                .extracting(PromotionDto.RuleResponse::brandId)
                .isEqualTo(77L);
    }
}
