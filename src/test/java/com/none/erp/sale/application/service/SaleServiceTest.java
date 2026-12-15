package com.none.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.inventory.domain.repository.InventoryMovementRepository;
import com.none.erp.register.domain.model.Register;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.sale.application.dto.SaleDto;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.model.SaleTax;
import com.none.erp.sale.domain.repository.SaleNumberRepository;
import com.none.erp.sale.domain.repository.SaleOutboxRepository;
import com.none.erp.sale.domain.repository.SalePriceRepository;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.sale.domain.repository.SaleTaxRepository;
import com.none.erp.sale.event.SaleCompletedEvent;
import com.none.erp.shared.event.DomainEventPublisher;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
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
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {
    private static ObjectMapper mapper() { return new ObjectMapper().findAndRegisterModules(); }

    private static final Long USER = 7L;
    private static final Long ORG = 42L;
    private static final Long STORE = 100L;
    private static final Long REGISTER = 10L;
    private static final Long SESSION = 20L;
    private static final Long WAREHOUSE = 500L;
    private static final Long PRODUCT = 30L;
    private static final Long UNIT = 40L;
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 8, 22);

    @Mock private SaleRepository saleRepository;
    @Mock private SaleTaxRepository saleTaxRepository;
    @Mock private SaleNumberRepository saleNumberRepository;
    @Mock private SaleOutboxRepository outboxRepository;
    @Mock private SalePriceRepository salePriceRepository;
    @Mock private RegisterSessionRepository sessionRepository;
    @Mock private InventoryMovementRepository movementRepository;
    @Mock private InventoryMovementService inventoryMovementService;
    @Mock private AuditLogWriter auditLogWriter;
    @Mock private SaleFailureStateService saleFailureStateService;
    @Mock private ObjectProvider<SalePaymentPort> paymentPortProvider;
    @Mock private SalePaymentPort paymentPort;
    @Mock private SaleCalculator saleCalculator;
    @Mock private SaleTaxContextResolver taxContextResolver;
    @Mock private SaleRecalculationService recalculationService;
    @Mock private DomainEventPublisher domainEventPublisher;
    @Mock private ObjectProvider<SalePricingSnapshotWriter> pricingSnapshotWriterProvider;

    @AfterEach
    void clearContext() { CurrentUserContext.clear(); }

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

    private Register register() {
        return new Register(REGISTER, ORG, STORE, null, "REG-1", "Counter", WAREHOUSE,
                null, null, null, true, null, null, OffsetDateTime.now(), OffsetDateTime.now());
    }

    private RegisterSession openSession() {
        return new RegisterSession(SESSION, REGISTER, register(), USER, null, null, null,
                OffsetDateTime.now(), null, BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "OPEN", BUSINESS_DATE, OffsetDateTime.now(), OffsetDateTime.now());
    }

    private RegisterSession closedSession() {
        return new RegisterSession(SESSION, REGISTER, register(), USER, null, null, null,
                OffsetDateTime.now(), OffsetDateTime.now(), BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "CLOSED", BUSINESS_DATE, OffsetDateTime.now(), OffsetDateTime.now());
    }

    private SaleDto.CreateSaleLineRequest lineRequest(BigDecimal taxable, BigDecimal tax) {
        return new SaleDto.CreateSaleLineRequest(1, PRODUCT, null, null, UNIT, "890",
                new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("50"),
                BigDecimal.ZERO, taxable, tax, BigDecimal.ZERO);
    }

    private SaleDto.CreateSaleRequest createRequest(List<SaleDto.CreateSaleLineRequest> lines,
                                                    List<SaleDto.TaxSnapshotRequest> taxes) {
        return new SaleDto.CreateSaleRequest(STORE, REGISTER, SESSION, null, USER, "regular", "inr",
                "client-1", BUSINESS_DATE, lines, taxes);
    }

    /** Deterministic server calculation: 100 gross, 18 tax, 118 grand total. */
    private SaleCalculator.Result serverResult() {
        SaleCalculator.LineResult line = new SaleCalculator.LineResult(
                1, new BigDecimal("100.00"), new BigDecimal("0.00"), new BigDecimal("100.00"),
                new BigDecimal("18.00"), new BigDecimal("118.00"), new BigDecimal("0.00"),
                new BigDecimal("118.00"), null);
        SaleCalculator.Totals totals = new SaleCalculator.Totals(
                new BigDecimal("100.00"), new BigDecimal("0.00"), new BigDecimal("18.00"),
                new BigDecimal("118.00"));
        List<SaleTax> taxes = List.of(
                new SaleTax("CGST", "CGST", new BigDecimal("9.0000"), new BigDecimal("100.00"), new BigDecimal("9.00")),
                new SaleTax("SGST", "SGST", new BigDecimal("9.0000"), new BigDecimal("100.00"), new BigDecimal("9.00")));
        return new SaleCalculator.Result(List.of(line), totals, taxes);
    }

    private void stubServerCalculation() {
        SaleCalculator.Input input = new SaleCalculator.Input("29", "29", false, List.of());
        when(taxContextResolver.resolve(eq(ORG), any(Sale.class))).thenReturn(input);
        when(saleCalculator.calculate(input)).thenReturn(serverResult());
    }

    private void stubDraftCreationEcho() {
        when(saleRepository.create(any(Sale.class))).thenAnswer(invocation -> {
            Sale input = invocation.getArgument(0);
            return new Sale(90L, input.getOrganizationId(), input.getStoreId(), input.getRegisterId(),
                    input.getRegisterSessionId(), input.getSaleNo(), input.getSaleType(), input.getStatus(),
                    input.getCustomerId(), input.getEmployeeId(), input.getBusinessDate(), input.getSoldAt(),
                    input.getSubtotal(), input.getDiscountAmount(), input.getTaxAmount(), input.getRoundingAmount(),
                    input.getGrandTotal(), input.getCurrency(), input.getOriginalSaleId(), input.getIdempotencyKey(),
                    input.getVersion(), input.getCreatedAt(), input.getUpdatedAt(), input.getLines());
        });
    }

    @Test
    void completePublishesSaleCompletedEventCarryingSaleData() {
        CurrentUserContext.set(USER, ORG);
        Sale sale = new Sale(90L, ORG, STORE, REGISTER, SESSION, "SL-1", "REGULAR", "DRAFT",
                55L, USER, BUSINESS_DATE, OffsetDateTime.now(),
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("18.00"), BigDecimal.ZERO,
                new BigDecimal("118.00"), "INR", null, "client-1", 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of());
        Sale completed = new Sale(90L, ORG, STORE, REGISTER, SESSION, "SL-1", "REGULAR", "COMPLETED",
                55L, USER, sale.getBusinessDate(), sale.getSoldAt(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getRoundingAmount(), sale.getGrandTotal(), sale.getCurrency(), null,
                sale.getIdempotencyKey(), 1L, sale.getCreatedAt(), OffsetDateTime.now(), List.of());
        when(saleRepository.findById(90L, ORG)).thenReturn(Optional.of(sale));
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(paymentPortProvider.getIfAvailable()).thenReturn(paymentPort);
        when(paymentPort.paymentMethodType(ORG, 1L)).thenReturn("CASH");
        when(paymentPort.findCapture(eq(ORG), eq(90L), eq("sale-completion:90"))).thenReturn(Optional.empty());
        when(paymentPort.capture(eq(ORG), eq(90L), eq("INR"), eq(new BigDecimal("118.00")),
                eq("sale-completion:90"), eq(new BigDecimal("118.00")), eq(new BigDecimal("0.00")), any()))
                .thenReturn(new SalePaymentPort.PaymentCaptureResult(true, "captured", new BigDecimal("118.00"),
                        new BigDecimal("118.00"), new BigDecimal("0.00")));
        when(saleRepository.updateStatus(eq(90L), eq(ORG), eq("COMPLETED"), eq(0L), any()))
                .thenReturn(Optional.of(completed));

        service().complete(90L, new SaleDto.CompletionRequest(0L, List.of(
                new SaleDto.PaymentAllocationRequest(1L, new BigDecimal("118.00"), null, null,
                        "SUCCESS", null, null))));

        ArgumentCaptor<SaleCompletedEvent> captor = ArgumentCaptor.forClass(SaleCompletedEvent.class);
        verify(domainEventPublisher).publish(captor.capture());
        SaleCompletedEvent event = captor.getValue();
        assertThat(event.saleId()).isEqualTo(90L);
        assertThat(event.saleNo()).isEqualTo("SL-1");
        assertThat(event.organizationId()).isEqualTo(ORG);
        assertThat(event.storeId()).isEqualTo(STORE);
        assertThat(event.customerId()).isEqualTo(55L);
        assertThat(event.currency()).isEqualTo("INR");
        assertThat(event.taxAmount()).isEqualByComparingTo("18.00");
        assertThat(event.grandTotal()).isEqualByComparingTo("118.00");
        assertThat(event.eventType()).isEqualTo("SALE_COMPLETED");
        assertThat(event.aggregateId()).isEqualTo(90L);
        // The outbox append remains complementary to the in-process event.
        verify(outboxRepository).append(eq(ORG), eq("SALE"), eq(90L), eq("SALE_COMPLETED"), eq(1), any(String.class), any());
    }

    @Test
    void createComputesServerAuthoritativeTotalsAndSnapshots() {
        CurrentUserContext.set(USER, ORG);
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(saleRepository.findByIdempotencyKey("client-1", ORG)).thenReturn(Optional.empty());
        when(movementRepository.productExists(PRODUCT, ORG)).thenReturn(true);
        when(movementRepository.productUnitBelongsToProduct(UNIT, PRODUCT, ORG)).thenReturn(true);
        when(salePriceRepository.findCurrentPrice(ORG, STORE, REGISTER, PRODUCT, UNIT, null, new BigDecimal("2")))
                .thenReturn(Optional.of(new BigDecimal("50")));
        when(saleNumberRepository.nextNumber(eq(ORG), eq(STORE), eq(LocalDate.of(2026, 4, 1)))).thenReturn(1L);
        stubServerCalculation();
        stubDraftCreationEcho();

        SaleDto.SaleResponse response = service().create(createRequest(
                List.of(lineRequest(null, null)), null));

        assertThat(response.id()).isEqualTo(90L);
        assertThat(response.status()).isEqualTo("DRAFT");
        assertThat(response.subtotal()).isEqualByComparingTo("100.00");
        assertThat(response.taxAmount()).isEqualByComparingTo("18.00");
        assertThat(response.grandTotal()).isEqualByComparingTo("118.00");
        assertThat(response.lines()).singleElement().satisfies(line -> {
            assertThat(line.taxableAmount()).isEqualByComparingTo("100.00");
            assertThat(line.taxAmount()).isEqualByComparingTo("18.00");
            assertThat(line.netAmount()).isEqualByComparingTo("118.00");
        });
        verify(saleTaxRepository).createAll(eq(90L), anyList());
        verify(inventoryMovementService).reserve(eq(WAREHOUSE), eq(PRODUCT), eq(null), eq(UNIT), eq(new BigDecimal("2")));
        verify(auditLogWriter).write(eq(ORG), eq(USER), eq("SALE"), eq(90L), eq("CREATE"), eq(null), any(String.class));
    }

    @Test
    void createOverridesWrongClientTaxWhenClientTaxIsZero() {
        CurrentUserContext.set(USER, ORG);
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(saleRepository.findByIdempotencyKey("client-1", ORG)).thenReturn(Optional.empty());
        when(movementRepository.productExists(PRODUCT, ORG)).thenReturn(true);
        when(movementRepository.productUnitBelongsToProduct(UNIT, PRODUCT, ORG)).thenReturn(true);
        when(salePriceRepository.findCurrentPrice(ORG, STORE, REGISTER, PRODUCT, UNIT, null, new BigDecimal("2")))
                .thenReturn(Optional.of(new BigDecimal("50")));
        when(saleNumberRepository.nextNumber(eq(ORG), eq(STORE), eq(LocalDate.of(2026, 4, 1)))).thenReturn(1L);
        stubServerCalculation();
        stubDraftCreationEcho();

        // Client claims zero tax; server must override to the authoritative 18.00.
        SaleDto.SaleResponse response = service().create(createRequest(
                List.of(lineRequest(new BigDecimal("100.00"), BigDecimal.ZERO)), null));

        assertThat(response.taxAmount()).isEqualByComparingTo("18.00");
        assertThat(response.grandTotal()).isEqualByComparingTo("118.00");
    }

    @Test
    void createRejectsDivergentClientTaxThatDoesNotReconcile() {
        CurrentUserContext.set(USER, ORG);
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(saleRepository.findByIdempotencyKey("client-1", ORG)).thenReturn(Optional.empty());
        when(movementRepository.productExists(PRODUCT, ORG)).thenReturn(true);
        when(movementRepository.productUnitBelongsToProduct(UNIT, PRODUCT, ORG)).thenReturn(true);
        when(salePriceRepository.findCurrentPrice(ORG, STORE, REGISTER, PRODUCT, UNIT, null, new BigDecimal("2")))
                .thenReturn(Optional.of(new BigDecimal("50")));
        stubServerCalculation();

        // Client sends a non-zero but wrong tax (5.00) that will not reconcile with 18.00.
        assertThatThrownBy(() -> service().create(createRequest(
                List.of(lineRequest(new BigDecimal("100.00"), new BigDecimal("5.00"))), null)))
                .isInstanceOf(SaleExceptions.Conflict.class)
                .hasMessageContaining("does not reconcile");
        verify(saleRepository, never()).create(any());
    }

    @Test
    void createReturnsExistingSaleForDuplicateIdempotencyKey() {
        CurrentUserContext.set(USER, ORG);
        Sale existing = draftSale(0L, List.of());
        when(saleRepository.findByIdempotencyKey("client-1", ORG)).thenReturn(Optional.of(existing));

        SaleDto.SaleResponse response = service().create(createRequest(
                List.of(lineRequest(null, null)), null));

        assertThat(response.id()).isEqualTo(90L);
        verify(saleRepository, never()).create(any());
        verify(taxContextResolver, never()).resolve(any(), any());
    }

    @Test
    void createRejectsInvalidProductLine() {
        CurrentUserContext.set(USER, ORG);
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(saleRepository.findByIdempotencyKey("client-1", ORG)).thenReturn(Optional.empty());
        when(movementRepository.productExists(PRODUCT, ORG)).thenReturn(false);

        assertThatThrownBy(() -> service().create(createRequest(
                List.of(lineRequest(null, null)), null)))
                .isInstanceOf(SaleExceptions.InvalidLine.class)
                .hasMessageContaining("Product not found");
    }

    @Test
    void createRejectsStalePrice() {
        CurrentUserContext.set(USER, ORG);
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(saleRepository.findByIdempotencyKey("client-1", ORG)).thenReturn(Optional.empty());
        when(movementRepository.productExists(PRODUCT, ORG)).thenReturn(true);
        when(movementRepository.productUnitBelongsToProduct(UNIT, PRODUCT, ORG)).thenReturn(true);
        when(salePriceRepository.findCurrentPrice(ORG, STORE, REGISTER, PRODUCT, UNIT, null, new BigDecimal("2")))
                .thenReturn(Optional.of(new BigDecimal("55")));

        assertThatThrownBy(() -> service().create(createRequest(
                List.of(lineRequest(null, null)), null)))
                .isInstanceOf(SaleExceptions.StalePrice.class);
    }

    @Test
    void createRejectsClosedSession() {
        CurrentUserContext.set(USER, ORG);
        when(saleRepository.findByIdempotencyKey("client-1", ORG)).thenReturn(Optional.empty());
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(closedSession()));

        assertThatThrownBy(() -> service().create(createRequest(
                List.of(lineRequest(null, null)), null)))
                .isInstanceOf(SaleExceptions.SessionClosed.class);
    }

    @Test
    void createPropagatesDiscountExceedsGrossFromCalculator() {
        CurrentUserContext.set(USER, ORG);
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(saleRepository.findByIdempotencyKey("client-1", ORG)).thenReturn(Optional.empty());
        when(movementRepository.productExists(PRODUCT, ORG)).thenReturn(true);
        when(movementRepository.productUnitBelongsToProduct(UNIT, PRODUCT, ORG)).thenReturn(true);
        when(salePriceRepository.findCurrentPrice(ORG, STORE, REGISTER, PRODUCT, UNIT, null, new BigDecimal("2")))
                .thenReturn(Optional.of(new BigDecimal("50")));
        SaleCalculator.Input input = new SaleCalculator.Input("29", "29", false, List.of());
        when(taxContextResolver.resolve(eq(ORG), any(Sale.class))).thenReturn(input);
        when(saleCalculator.calculate(input))
                .thenThrow(new SaleExceptions.InvalidLine("Discount cannot exceed gross amount for line 1"));

        assertThatThrownBy(() -> service().create(createRequest(
                List.of(lineRequest(null, null)), null)))
                .isInstanceOf(SaleExceptions.InvalidLine.class)
                .hasMessageContaining("Discount cannot exceed gross");
    }

    @Test
    void completeAllowsCashChangeAndWritesCompletionOutboxEvent() {
        CurrentUserContext.set(USER, ORG);
        Sale sale = draftSaleWithTotal(new BigDecimal("100.00"));
        Sale completed = completedSale(sale);
        when(saleRepository.findById(90L, ORG)).thenReturn(Optional.of(sale));
        when(paymentPortProvider.getIfAvailable()).thenReturn(paymentPort);
        when(paymentPort.findCapture(ORG, 90L, "sale-completion:90")).thenReturn(Optional.empty());
        when(paymentPort.paymentMethodType(ORG, 1L)).thenReturn("CASH");
        when(paymentPort.capture(eq(ORG), eq(90L), eq("INR"), eq(new BigDecimal("100.00")),
                eq("sale-completion:90"), eq(new BigDecimal("120.00")), eq(new BigDecimal("20.00")), anyList()))
                .thenReturn(new SalePaymentPort.PaymentCaptureResult(true, "captured", new BigDecimal("120.00"),
                        new BigDecimal("100.00"), new BigDecimal("20.00")));
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(saleRepository.updateStatus(eq(90L), eq(ORG), eq("COMPLETED"), eq(0L), any()))
                .thenReturn(Optional.of(completed));

        SaleDto.CompletionResponse response = service().complete(90L, new SaleDto.CompletionRequest(0L, List.of(
                new SaleDto.PaymentAllocationRequest(1L, new BigDecimal("120.00"), null, null,
                        "SUCCESS", null, null))));

        assertThat(response.paidAmount()).isEqualByComparingTo("120.00");
        assertThat(response.changeAmount()).isEqualByComparingTo("20.00");
        verify(outboxRepository).append(eq(ORG), eq("SALE"), eq(90L), eq("SALE_COMPLETED"), eq(1), any(String.class), any());
    }

    @Test
    void completeRejectsPaymentMismatchBeforeCallingPaymentPort() {
        CurrentUserContext.set(USER, ORG);
        Sale sale = draftSaleWithTotal(new BigDecimal("100.00"));
        when(saleRepository.findById(90L, ORG)).thenReturn(Optional.of(sale));
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));

        assertThatThrownBy(() -> service().complete(90L, new SaleDto.CompletionRequest(0L, List.of(
                new SaleDto.PaymentAllocationRequest(1L, new BigDecimal("99.00"), null, null,
                        "SUCCESS", null, null)))))
                .isInstanceOf(SaleExceptions.Conflict.class)
                .hasMessageContaining("cover sale grand total");
        verify(paymentPortProvider, never()).getIfAvailable();
    }

    @Test
    void completeMarksPaymentFailedWhenGatewayThrows() {
        CurrentUserContext.set(USER, ORG);
        Sale sale = draftSaleWithTotal(new BigDecimal("100.00"));
        when(saleRepository.findById(90L, ORG)).thenReturn(Optional.of(sale));
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(paymentPortProvider.getIfAvailable()).thenReturn(paymentPort);
        when(paymentPort.findCapture(ORG, 90L, "sale-completion:90")).thenReturn(Optional.empty());
        when(paymentPort.paymentMethodType(ORG, 1L)).thenReturn("CASH");
        when(paymentPort.capture(any(), any(), any(), any(), any(), any(), any(), anyList()))
                .thenThrow(new RuntimeException("gateway offline"));

        assertThatThrownBy(() -> service().complete(90L, new SaleDto.CompletionRequest(0L, List.of(
                new SaleDto.PaymentAllocationRequest(1L, new BigDecimal("100.00"), null, null,
                        "SUCCESS", null, null)))))
                .isInstanceOf(SaleExceptions.PaymentFailed.class)
                .hasMessageContaining("gateway offline");
        verify(saleFailureStateService).markPaymentFailed(eq(sale), eq(ORG), eq(USER), eq(0L), eq("gateway offline"));
        verify(inventoryMovementService, never()).consumeReserved(any());
    }

    @Test
    void voidReleasesReservedStockAndMarksSaleVoided() {
        CurrentUserContext.set(USER, ORG);
        SaleLine line = new SaleLine(41L, 90L, 1, PRODUCT, null, null, UNIT, "890",
                new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("50.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"),
                new BigDecimal("18.00"), new BigDecimal("118.00"), new BigDecimal("60.00"),
                new BigDecimal("58.00"), OffsetDateTime.now());
        Sale sale = draftSale(0L, List.of(line));
        Sale voided = voidedSale(sale);
        when(saleRepository.findById(90L, ORG)).thenReturn(Optional.of(sale));
        when(sessionRepository.findByIdAndStoreId(SESSION, STORE)).thenReturn(Optional.of(openSession()));
        when(saleRepository.updateStatus(eq(90L), eq(ORG), eq("VOIDED"), eq(0L), any()))
                .thenReturn(Optional.of(voided));

        SaleDto.SaleResponse response = service().voidSale(90L, new SaleDto.VoidRequest("Cashier error", 0L));

        assertThat(response.status()).isEqualTo("VOIDED");
        verify(inventoryMovementService).releaseReservation(eq(WAREHOUSE), eq(PRODUCT), eq(null), eq(UNIT),
                eq(new BigDecimal("2")));
        verify(auditLogWriter).write(eq(ORG), eq(USER), eq("SALE"), eq(90L), eq("VOID"),
                any(String.class), any(String.class));
    }

    @Test
    void voidReturnsExistingWhenAlreadyVoided() {
        CurrentUserContext.set(USER, ORG);
        Sale sale = voidedSale(draftSale(1L, List.of()));
        when(saleRepository.findById(90L, ORG)).thenReturn(Optional.of(sale));

        SaleDto.SaleResponse response = service().voidSale(90L, new SaleDto.VoidRequest("dup", 1L));

        assertThat(response.status()).isEqualTo("VOIDED");
        verify(saleRepository, never()).updateStatus(any(), any(), any(), any(), any());
    }

    @Test
    void getReturnsTenantScopedSale() {
        CurrentUserContext.set(USER, ORG);
        Sale sale = draftSale(0L, List.of());
        when(saleRepository.findById(90L, ORG)).thenReturn(Optional.of(sale));

        SaleDto.SaleResponse response = service().get(90L);

        assertThat(response.id()).isEqualTo(90L);
        verify(saleRepository).findById(90L, ORG);
    }

    @Test
    void getThrowsNotFoundWhenMissing() {
        CurrentUserContext.set(USER, ORG);
        when(saleRepository.findById(91L, ORG)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service().get(91L)).isInstanceOf(SaleExceptions.NotFound.class);
    }

    @Test
    void listReturnsPagedTenantScopedResults() {
        CurrentUserContext.set(USER, ORG);
        Sale sale = draftSale(0L, List.of());
        when(saleRepository.findAll(eq(ORG), eq("DRAFT"), eq(STORE), eq(null), eq(null),
                eq(BUSINESS_DATE), eq(null), eq(20), eq(0))).thenReturn(List.of(sale));
        when(saleRepository.count(eq(ORG), eq("DRAFT"), eq(STORE), eq(null), eq(null),
                eq(BUSINESS_DATE), eq(null))).thenReturn(1L);

        var page = service().list("draft", STORE, null, null, BUSINESS_DATE, null, 0, 20);

        assertThat(page.content()).singleElement().satisfies(s -> assertThat(s.id()).isEqualTo(90L));
        assertThat(page.totalElements()).isEqualTo(1L);
    }

    @Test
    void recalculatePersistsAndReturnsRefreshedDraft() {
        CurrentUserContext.set(USER, ORG);
        Sale refreshed = draftSale(1L, List.of());
        when(saleRepository.findById(90L, ORG)).thenReturn(Optional.of(refreshed));

        SaleDto.SaleResponse response = service().recalculate(90L, 0L);

        assertThat(response.id()).isEqualTo(90L);
        verify(recalculationService).recalculateAndPersist(90L, 0L);
        verify(saleRepository).findById(90L, ORG);
    }

    @Test
    void recalculatePropagatesInvalidStateForNonDraft() {
        CurrentUserContext.set(USER, ORG);
        lenient().when(saleRepository.findById(90L, ORG))
                .thenReturn(Optional.of(completedSale(draftSale(1L, List.of()))));
        when(recalculationService.recalculateAndPersist(90L, 1L))
                .thenThrow(new SaleExceptions.InvalidState(90L, "COMPLETED"));

        assertThatThrownBy(() -> service().recalculate(90L, 1L))
                .isInstanceOf(SaleExceptions.InvalidState.class);
        verify(saleRepository, never()).findById(any(), any());
    }

    // --- fixtures -------------------------------------------------------

    private Sale draftSale(Long version, List<SaleLine> lines) {
        return new Sale(90L, ORG, STORE, REGISTER, SESSION, "SL-1", "REGULAR", "DRAFT",
                null, USER, BUSINESS_DATE, OffsetDateTime.now(),
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("18.00"), BigDecimal.ZERO,
                new BigDecimal("118.00"), "INR", null, "client-1", version,
                OffsetDateTime.now(), OffsetDateTime.now(), lines);
    }

    private Sale draftSaleWithTotal(BigDecimal grandTotal) {
        return new Sale(90L, ORG, STORE, REGISTER, SESSION, "SL-1", "REGULAR", "DRAFT",
                null, USER, BUSINESS_DATE, OffsetDateTime.now(),
                grandTotal, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                grandTotal, "INR", null, "client-1", 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of());
    }

    private Sale completedSale(Sale sale) {
        return new Sale(sale.getId(), ORG, STORE, REGISTER, SESSION, sale.getSaleNo(), "REGULAR", "COMPLETED",
                null, USER, sale.getBusinessDate(), sale.getSoldAt(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getRoundingAmount(), sale.getGrandTotal(), sale.getCurrency(), null,
                sale.getIdempotencyKey(), sale.getVersion() + 1, sale.getCreatedAt(), OffsetDateTime.now(),
                sale.getLines());
    }

    private Sale voidedSale(Sale sale) {
        return new Sale(sale.getId(), ORG, STORE, REGISTER, SESSION, sale.getSaleNo(), "REGULAR", "VOIDED",
                null, USER, sale.getBusinessDate(), sale.getSoldAt(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getRoundingAmount(), sale.getGrandTotal(), sale.getCurrency(), null,
                sale.getIdempotencyKey(), sale.getVersion() + 1, sale.getCreatedAt(), OffsetDateTime.now(),
                sale.getLines());
    }
}
