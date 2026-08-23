package com.ruledbooks.erp.pricing.application.service;

import com.ruledbooks.erp.pricing.application.dto.PromotionDto;
import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Promotion;
import com.ruledbooks.erp.pricing.domain.repository.PromotionRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PromotionServiceTest {
    @Mock PromotionRepository repository;
    @Mock AuditLogWriter auditLogWriter;
    private PromotionService service;
    @BeforeEach void setUp() { CurrentUserContext.set(7L, 42L); service = new PromotionService(repository, auditLogWriter); }
    @AfterEach void tearDown() { CurrentUserContext.clear(); }

    @Test void createsNormalizedPromotion() {
        OffsetDateTime from = OffsetDateTime.now(); OffsetDateTime to = from.plusDays(1);
        when(repository.codeExists(42L, "SAVE", null)).thenReturn(false);
        when(repository.create(any(Promotion.class))).thenAnswer(i -> i.getArgument(0));
        assertThat(service.create(new PromotionDto.CreatePromotionRequest(" save ", "Save", "PERCENTAGE", 1, from, to, false, "BEST_ONLY", 10L, List.of(), List.of())).code()).isEqualTo("SAVE");
    }

    @Test void rejectsUnsupportedPromotionRule() {
        OffsetDateTime from = OffsetDateTime.now(); OffsetDateTime to = from.plusDays(1);
        assertThatThrownBy(() -> service.create(new PromotionDto.CreatePromotionRequest("BOGO", "Buy one", "BOGO", 1, from, to, false, "BEST_ONLY", null, List.of(new PromotionDto.RuleRequest("BOGO", 1L, null, null, null, null)), List.of())))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("Unsupported promotion rule type");
        verifyNoInteractions(repository);
    }

    @Test void rejectsNegativePriorityAndInvalidWindow() {
        OffsetDateTime from = OffsetDateTime.now();
        assertThatThrownBy(() -> service.create(new PromotionDto.CreatePromotionRequest("SAVE", "Save", "PERCENTAGE", -1, from, from, false, "BEST_ONLY", null, null, null)))
                .isInstanceOf(RuntimeException.class).hasMessageContaining("Invalid promotion");
        verifyNoInteractions(repository);
    }
}
