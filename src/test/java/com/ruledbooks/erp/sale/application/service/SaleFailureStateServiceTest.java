package com.ruledbooks.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.sale.domain.model.Sale;
import com.ruledbooks.erp.sale.domain.repository.SaleRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleFailureStateServiceTest {
    @Mock private SaleRepository saleRepository;
    @Mock private AuditLogWriter auditLogWriter;

    @Test
    void marksPaymentFailedAndWritesStructuredAuditJson() {
        OffsetDateTime now = OffsetDateTime.now();
        Sale draft = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "DRAFT",
                null, 7L, LocalDate.of(2026, 8, 22), now,
                new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("104.50"), "INR", null, "client-1", 0L,
                now, now, List.of());
        Sale failed = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "PAYMENT_FAILED",
                null, 7L, draft.getBusinessDate(), draft.getSoldAt(), draft.getSubtotal(),
                draft.getDiscountAmount(), draft.getTaxAmount(), draft.getRoundingAmount(),
                draft.getGrandTotal(), draft.getCurrency(), null, draft.getIdempotencyKey(), 1L,
                draft.getCreatedAt(), OffsetDateTime.now(), List.of());
        when(saleRepository.updateStatus(eq(90L), eq(42L), eq("PAYMENT_FAILED"), eq(0L), any()))
                .thenReturn(Optional.of(failed));
        SaleFailureStateService service = new SaleFailureStateService(saleRepository, auditLogWriter,
                new ObjectMapper().findAndRegisterModules());

        Sale result = service.markPaymentFailed(draft, 42L, 7L, 0L, "Card declined \"insufficient funds\"");

        assertThat(result.getStatus()).isEqualTo("PAYMENT_FAILED");
        assertThat(result.getVersion()).isEqualTo(1L);
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("SALE"), eq(90L), eq("PAYMENT_FAILED"),
                isNull(), argThat(json -> json.contains("\"message\":\"Card declined \\\"insufficient funds\\\"\"")));
    }
}
