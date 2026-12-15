package com.none.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.inventory.domain.repository.InventoryMovementRepository;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.repository.SaleNumberRepository;
import com.none.erp.sale.domain.repository.SalePriceRepository;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.event.DomainEventPublisher;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Mockito test of the keyset (cursor) list plumbing: {@code afterId} must flow through the
 * service into the repository's {@code findAllAfter} overload and produce a PageResponse
 * with the documented "unknown totals" sentinel ({@code totalElements = -1}). The jOOQ
 * condition construction itself is thin DSLContext composition and is NOT exercised here —
 * that needs an integration test against a real database.
 */
@ExtendWith(MockitoExtension.class)
class SaleServiceCursorListTest {

    private static final Long ORG = 42L;

    @Mock private SaleRepository saleRepository;
    @Mock private AuditLogWriter auditLogWriter;
    @Mock private ObjectProvider<SalePricingSnapshotWriter> pricingSnapshotWriterProvider;
    @Mock private ObjectProvider<SalePaymentPort> paymentPortProvider;
    @Mock private SalePaymentPort paymentPort;
    @Mock private SaleCalculator saleCalculator;
    @Mock private SaleTaxContextResolver taxContextResolver;
    @Mock private SaleRecalculationService recalculationService;
    @Mock private DomainEventPublisher domainEventPublisher;
    @Mock private com.none.erp.sale.domain.repository.SaleOutboxRepository outboxRepository;
    @Mock private com.none.erp.sale.application.service.SaleFailureStateService saleFailureStateService;
    @Mock private RegisterSessionRepository sessionRepository;
    @Mock private com.none.erp.sale.domain.repository.SaleTaxRepository saleTaxRepository;
    @Mock private SaleNumberRepository saleNumberRepository;
    @Mock private com.none.erp.sale.domain.repository.SalePriceRepository salePriceRepository;
    @Mock private InventoryMovementRepository movementRepository;
    @Mock private InventoryMovementService inventoryMovementService;

    @AfterEach
    void clearContext() { CurrentUserContext.clear(); }

    @Test
    void cursorListDelegatesToFindAllAfterWithoutCountOrOffset() {
        CurrentUserContext.set(7L, ORG);
        SaleService service = service();

        Sale row = sale(500L);
        when(saleRepository.findAllAfter(eq(ORG), eq(null), eq(null), eq(null), eq(null),
                eq(null), eq(null), eq(1000L), eq(20))).thenReturn(List.of(row));

        PageResponse<SaleDto.SaleResponse> response =
                service.list(null, null, null, null, null, null, 1000L, 20);

        assertThat(response.totalElements()).isEqualTo(-1);
        assertThat(response.totalPages()).isZero();
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).id()).isEqualTo(500L);
        verify(saleRepository).findAllAfter(eq(ORG), eq(null), eq(null), eq(null), eq(null),
                eq(null), eq(null), eq(1000L), eq(20));
        verifyNoMoreInteractions(saleRepository); // no count(), no findAll() in cursor mode
    }

    @Test
    void cursorListAppliesFiltersAndForwardsNormalizedStatus() {
        CurrentUserContext.set(7L, ORG);
        SaleService service = service();

        when(saleRepository.findAllAfter(eq(ORG), eq("COMPLETED"), eq(100L), eq(null), eq(null),
                eq(null), eq("abc"), eq(900L), eq(10))).thenReturn(List.of());

        PageResponse<SaleDto.SaleResponse> response =
                service.list(" COMPLETED ", 100L, null, null, null, "abc", 900L, 10);

        assertThat(response.totalElements()).isEqualTo(-1);
        assertThat(response.content()).isEmpty();
    }

    private SaleService service() {
        SaleValidationService validationService = new SaleValidationService(
                sessionRepository, movementRepository, salePriceRepository);
        SaleStockService stockService = new SaleStockService(inventoryMovementService);
        SaleCompletionService completionService = new SaleCompletionService(
                saleRepository, outboxRepository, stockService, validationService,
                auditLogWriter, mapper(), paymentPortProvider, saleFailureStateService,
                domainEventPublisher);
        return new SaleService(saleRepository, saleTaxRepository, saleNumberRepository,
                auditLogWriter, mapper(), saleCalculator, taxContextResolver, recalculationService,
                validationService, stockService, completionService, pricingSnapshotWriterProvider, false);
    }

    private static ObjectMapper mapper() { return new ObjectMapper().findAndRegisterModules(); }

    private static Sale sale(Long id) {
        return new Sale(id, ORG, 100L, 10L, 20L, "S-1", "SALE", "COMPLETED",
                null, 7L, LocalDate.of(2026, 9, 5), null,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                "INR", null, "idem-" + id, 0L, null, null, List.of());
    }
}
