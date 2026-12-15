package com.none.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.licensing.contract.LicensingContract;
import com.none.erp.licensing.domain.exception.LicensingExceptions;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.repository.SaleNumberRepository;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.sale.domain.repository.SaleTaxRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Wiring of the licensing subscription gate into sale draft creation: the guard runs first
 * (before any persistence), receives the caller's organization, and a subscription rejection
 * (LicensingExceptions.SubscriptionExpired, HTTP 409) aborts the draft before any write.
 */
@ExtendWith(MockitoExtension.class)
class SaleServiceLicenseGuardTest {

    private static final Long USER = 7L;
    private static final Long ORG = 42L;
    private static final Long STORE = 100L;

    @Mock private SaleRepository saleRepository;
    @Mock private SaleTaxRepository saleTaxRepository;
    @Mock private SaleNumberRepository saleNumberRepository;
    @Mock private AuditLogWriter auditLogWriter;
    @Mock private SaleCalculator saleCalculator;
    @Mock private SaleTaxContextResolver taxContextResolver;
    @Mock private SaleRecalculationService recalculationService;
    @Mock private LicensingContract licensingContract;
    @Mock private ObjectProvider<SalePricingSnapshotWriter> pricingSnapshotWriterProvider;
    @Mock private ObjectProvider<com.none.erp.sale.application.service.SalePaymentPort> paymentPortProvider;
    @Mock private RegisterSessionRepository sessionRepository;
    @Mock private com.none.erp.inventory.application.service.InventoryMovementService inventoryMovementService;
    @Mock private com.none.erp.inventory.domain.repository.InventoryMovementRepository movementRepository;
    @Mock private com.none.erp.sale.domain.repository.SalePriceRepository salePriceRepository;
    @Mock private com.none.erp.sale.domain.repository.SaleOutboxRepository outboxRepository;
    @Mock private com.none.erp.sale.application.service.SaleFailureStateService saleFailureStateService;
    @Mock private com.none.erp.shared.event.DomainEventPublisher domainEventPublisher;

    private SaleService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(USER, ORG);
        com.none.erp.sale.application.service.SaleValidationService validationService =
                new com.none.erp.sale.application.service.SaleValidationService(
                        sessionRepository, movementRepository, salePriceRepository);
        SaleStockService stockService = new SaleStockService(inventoryMovementService);
        SaleCompletionService completionService = new SaleCompletionService(
                saleRepository, outboxRepository, stockService, validationService,
                auditLogWriter, mapper(), paymentPortProvider, saleFailureStateService,
                domainEventPublisher);
        service = new SaleService(saleRepository, saleTaxRepository, saleNumberRepository,
                auditLogWriter, mapper(), saleCalculator, taxContextResolver, recalculationService,
                validationService, stockService, completionService, pricingSnapshotWriterProvider,
                licensingContract, false);
    }

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    private static ObjectMapper mapper() {
        return new ObjectMapper().registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
    }

    private SaleDto.CreateSaleRequest request() {
        return new SaleDto.CreateSaleRequest(STORE, 10L, 20L, null, USER, "regular", "inr",
                "idem-key-1", null, List.of(), List.of());
    }

    @Test
    void createConsultsTheSubscriptionGateWithTheCallerOrganizationBeforeAnyPersistence() {
        Sale existing = existingSale();
        when(saleRepository.findByIdempotencyKey(anyString(), eq(ORG))).thenReturn(Optional.of(existing));

        service.create(request());

        verify(licensingContract).assertSubscriptionAllowsTransactions(ORG);
        // nothing was written: the idempotency lookup short-circuits after the guard
        verify(saleRepository, never()).create(any(Sale.class));
    }

    @Test
    void createAbortsBeforeAnyWriteWhenTheSubscriptionBlocksTransactions() {
        doThrow(new LicensingExceptions.SubscriptionExpired("Subscription expired"))
                .when(licensingContract).assertSubscriptionAllowsTransactions(ORG);

        assertThatThrownBy(() -> service.create(request()))
                .isInstanceOf(LicensingExceptions.SubscriptionExpired.class)
                .hasMessageContaining("Subscription expired");

        verify(saleRepository, never()).lockIdempotencyKey(anyLong(), anyString());
        verify(saleRepository, never()).create(any(Sale.class));
    }

    private Sale existingSale() {
        return new Sale(1L, ORG, STORE, 10L, 20L, "SL-1", "REGULAR", "DRAFT", null, null,
                LocalDate.now(), OffsetDateTime.now(), BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, "INR", null, "idem-key-1",
                0L, OffsetDateTime.now(), OffsetDateTime.now(), List.of());
    }
}
