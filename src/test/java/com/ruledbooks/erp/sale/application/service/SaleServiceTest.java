package com.ruledbooks.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.inventory.application.service.InventoryMovementService;
import com.ruledbooks.erp.inventory.domain.repository.InventoryMovementRepository;
import com.ruledbooks.erp.register.domain.model.Register;
import com.ruledbooks.erp.register.domain.model.RegisterSession;
import com.ruledbooks.erp.register.domain.repository.RegisterSessionRepository;
import com.ruledbooks.erp.sale.application.dto.SaleDto;
import com.ruledbooks.erp.sale.domain.exception.SaleExceptions;
import com.ruledbooks.erp.sale.domain.model.Sale;
import com.ruledbooks.erp.sale.domain.model.SaleLine;
import com.ruledbooks.erp.sale.domain.repository.SaleNumberRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleOutboxRepository;
import com.ruledbooks.erp.sale.domain.repository.SalePriceRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleTaxRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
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
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleServiceTest {
    private static ObjectMapper mapper() { return new ObjectMapper().findAndRegisterModules(); }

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

    @AfterEach
    void clearContext() { CurrentUserContext.clear(); }

    @Test
    void createCreatesTenantScopedDraftAndCalculatesTotals() {
        CurrentUserContext.set(7L, 42L);
        Register register = new Register(10L, 100L, null, "REG-1", "Counter", 500L,
                null, null, null, true, OffsetDateTime.now(), OffsetDateTime.now());
        RegisterSession session = new RegisterSession(20L, 10L, register, 7L, null, null, null,
                OffsetDateTime.now(), null, BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "OPEN", LocalDate.of(2026, 8, 22), OffsetDateTime.now(), OffsetDateTime.now());
        when(sessionRepository.findByIdAndStoreId(20L, 100L)).thenReturn(Optional.of(session));
        when(movementRepository.productExists(30L, 42L)).thenReturn(true);
        when(movementRepository.productUnitBelongsToProduct(40L, 30L, 42L)).thenReturn(true);
        when(saleNumberRepository.nextNumber(eq(42L), eq(100L), eq(LocalDate.of(2026, 4, 1)))).thenReturn(1L);
        when(salePriceRepository.findCurrentPrice(42L, 100L, 10L, 30L, 40L, null, new BigDecimal("2")))
                .thenReturn(Optional.of(new BigDecimal("50.00")));
        when(saleRepository.create(any(Sale.class))).thenAnswer(invocation -> {
            Sale input = invocation.getArgument(0);
            return new Sale(90L, input.getOrganizationId(), input.getStoreId(), input.getRegisterId(),
                    input.getRegisterSessionId(), input.getSaleNo(), input.getSaleType(), input.getStatus(),
                    input.getCustomerId(), input.getEmployeeId(), input.getBusinessDate(), input.getSoldAt(),
                    input.getSubtotal(), input.getDiscountAmount(), input.getTaxAmount(), input.getRoundingAmount(),
                    input.getGrandTotal(), input.getCurrency(), input.getOriginalSaleId(), input.getIdempotencyKey(),
                    input.getVersion(), input.getCreatedAt(), input.getUpdatedAt(), input.getLines());
        });

        SaleService service = new SaleService(saleRepository, saleTaxRepository, saleNumberRepository, outboxRepository, salePriceRepository, sessionRepository, movementRepository,
                inventoryMovementService, auditLogWriter, mapper(), paymentPortProvider, saleFailureStateService);
        SaleDto.SaleResponse response = service.create(new SaleDto.CreateSaleRequest(
                100L, 10L, 20L, null, 7L, "regular", "inr", "client-1", null,
                List.of(new SaleDto.CreateSaleLineRequest(1, 30L, null, null, 40L, "890", 
                        new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("50"),
                        new BigDecimal("5"), new BigDecimal("95"), new BigDecimal("9.50"), BigDecimal.ZERO)),
                List.of(new SaleDto.TaxSnapshotRequest("GST", "TOTAL", new BigDecimal("10.00"),
                        new BigDecimal("95.00"), new BigDecimal("9.50")))));

        assertThat(response.id()).isEqualTo(90L);
        assertThat(response.status()).isEqualTo("DRAFT");
        assertThat(response.subtotal()).isEqualByComparingTo("100.00");
        assertThat(response.grandTotal()).isEqualByComparingTo("104.50");
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("SALE"), eq(90L), eq("CREATE"), eq(null), any(String.class));
    }

    @Test
    void completeAllowsCashChangeAndWritesCompletionOutboxEvent() {
        CurrentUserContext.set(7L, 42L);
        Register register = new Register(10L, 100L, null, "REG-1", "Counter", 500L,
                null, null, null, true, OffsetDateTime.now(), OffsetDateTime.now());
        RegisterSession session = new RegisterSession(20L, 10L, register, 7L, null, null, null,
                OffsetDateTime.now(), null, BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "OPEN", LocalDate.of(2026, 8, 22), OffsetDateTime.now(), OffsetDateTime.now());
        Sale sale = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "DRAFT",
                null, 7L, LocalDate.of(2026, 8, 22), OffsetDateTime.now(),
                new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("100.00"), "INR", null, "client-1", 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of());
        Sale completed = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "COMPLETED",
                null, 7L, sale.getBusinessDate(), sale.getSoldAt(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getRoundingAmount(), sale.getGrandTotal(), sale.getCurrency(), null,
                sale.getIdempotencyKey(), 1L, sale.getCreatedAt(), OffsetDateTime.now(), List.of());
        when(saleRepository.findById(90L, 42L)).thenReturn(Optional.of(sale));
        when(paymentPortProvider.getIfAvailable()).thenReturn(paymentPort);
        when(paymentPort.paymentMethodType(42L, 1L)).thenReturn("CASH");
        when(paymentPort.capture(eq(42L), eq(90L), eq("INR"), eq(new BigDecimal("100.00")),
                eq("sale-completion:90"), eq(new BigDecimal("120.00")), eq(new BigDecimal("20.00")), any()))
                .thenReturn(new SalePaymentPort.PaymentCaptureResult(true, "captured", new BigDecimal("120.00"),
                        new BigDecimal("100.00"), new BigDecimal("20.00")));
        when(sessionRepository.findByIdAndStoreId(20L, 100L)).thenReturn(Optional.of(session));
        when(saleRepository.updateStatus(eq(90L), eq(42L), eq("COMPLETED"), eq(0L), any()))
                .thenReturn(Optional.of(completed));
        SaleService service = new SaleService(saleRepository, saleTaxRepository, saleNumberRepository, outboxRepository, salePriceRepository, sessionRepository, movementRepository,
                inventoryMovementService, auditLogWriter, mapper(), paymentPortProvider, saleFailureStateService);

        SaleDto.CompletionResponse response = service.complete(90L, new SaleDto.CompletionRequest(0L, List.of(
                new SaleDto.PaymentAllocationRequest(1L, new BigDecimal("120.00"), null, null,
                        "SUCCESS", null, null))));

        assertThat(response.paidAmount()).isEqualByComparingTo("120.00");
        assertThat(response.changeAmount()).isEqualByComparingTo("20.00");
        verify(outboxRepository).append(eq(42L), eq("SALE"), eq(90L), eq("SALE_COMPLETED"), eq(1), any(String.class), any());
        verify(paymentPort).capture(eq(42L), eq(90L), eq("INR"), eq(new BigDecimal("100.00")),
                eq("sale-completion:90"), eq(new BigDecimal("120.00")), eq(new BigDecimal("20.00")), argThat(allocations ->
                allocations.size() == 1 && allocations.get(0).amount().compareTo(new BigDecimal("100.00")) == 0));
    }

    @Test
    void paymentFailureMarksSaleFailedWithoutReleasingReservation() {
        CurrentUserContext.set(7L, 42L);
        Register register = new Register(10L, 100L, null, "REG-1", "Counter", 500L,
                null, null, null, true, OffsetDateTime.now(), OffsetDateTime.now());
        RegisterSession session = new RegisterSession(20L, 10L, register, 7L, null, null, null,
                OffsetDateTime.now(), null, BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "OPEN", LocalDate.of(2026, 8, 22), OffsetDateTime.now(), OffsetDateTime.now());
        Sale sale = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "DRAFT",
                null, 7L, LocalDate.of(2026, 8, 22), OffsetDateTime.now(),
                new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("100.00"), "INR", null, "client-1", 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of());
        when(saleRepository.findById(90L, 42L)).thenReturn(Optional.of(sale));
        when(sessionRepository.findByIdAndStoreId(20L, 100L)).thenReturn(Optional.of(session));
        when(paymentPortProvider.getIfAvailable()).thenReturn(paymentPort);
        when(paymentPort.paymentMethodType(42L, 1L)).thenReturn("CASH");
        when(paymentPort.capture(eq(42L), eq(90L), eq("INR"), eq(new BigDecimal("100.00")),
                eq("sale-completion:90"), eq(new BigDecimal("100.00")), eq(new BigDecimal("0.00")), any()))
                .thenThrow(new RuntimeException("gateway offline"));
        SaleService service = new SaleService(saleRepository, saleTaxRepository, saleNumberRepository, outboxRepository, salePriceRepository, sessionRepository, movementRepository,
                inventoryMovementService, auditLogWriter, mapper(), paymentPortProvider, saleFailureStateService);

        assertThatThrownBy(() -> service.complete(90L, new SaleDto.CompletionRequest(0L, List.of(
                new SaleDto.PaymentAllocationRequest(1L, new BigDecimal("100.00"), null, null,
                        "SUCCESS", null, null)))))
                .isInstanceOf(SaleExceptions.PaymentFailed.class)
                .hasMessageContaining("gateway offline");
        verify(saleFailureStateService).markPaymentFailed(eq(sale), eq(42L), eq(7L), eq(0L), eq("gateway offline"));
        verify(inventoryMovementService, never()).consumeReserved(any());
    }

    @Test
    void completeRejectsPaymentMismatchBeforeCallingPaymentPort() {
        CurrentUserContext.set(7L, 42L);
        Register register = new Register(10L, 100L, null, "REG-1", "Counter", 500L,
                null, null, null, true, OffsetDateTime.now(), OffsetDateTime.now());
        RegisterSession session = new RegisterSession(20L, 10L, register, 7L, null, null, null,
                OffsetDateTime.now(), null, BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "OPEN", LocalDate.of(2026, 8, 22), OffsetDateTime.now(), OffsetDateTime.now());
        Sale sale = new Sale(90L, 42L, 100L, 10L, 20L, "POS-1", "REGULAR", "DRAFT",
                null, 7L, LocalDate.of(2026, 8, 22), OffsetDateTime.now(),
                new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("100.00"), "INR", null, "client-1", 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of());
        when(saleRepository.findById(90L, 42L)).thenReturn(Optional.of(sale));
        when(sessionRepository.findByIdAndStoreId(20L, 100L)).thenReturn(Optional.of(session));
        SaleService service = new SaleService(saleRepository, saleTaxRepository, saleNumberRepository, outboxRepository, salePriceRepository, sessionRepository, movementRepository,
                inventoryMovementService, auditLogWriter, mapper(), paymentPortProvider, saleFailureStateService);

        assertThatThrownBy(() -> service.complete(90L, new SaleDto.CompletionRequest(0L, List.of(
                new SaleDto.PaymentAllocationRequest(1L, new BigDecimal("99.00"), null, null,
                        "SUCCESS", null, null)))))
                .isInstanceOf(SaleExceptions.Conflict.class)
                .hasMessageContaining("cover sale grand total");
        verify(paymentPortProvider, never()).getIfAvailable();
    }

    @Test
    void completeRejectsClosedSessionBeforeCapturingPayment() {
        CurrentUserContext.set(7L, 42L);
        Register register = new Register(10L, 100L, null, "REG-1", "Counter", 500L,
                null, null, null, true, OffsetDateTime.now(), OffsetDateTime.now());
        RegisterSession session = new RegisterSession(20L, 10L, register, 7L, null, null, null,
                OffsetDateTime.now(), OffsetDateTime.now(), BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "CLOSED", LocalDate.of(2026, 8, 22), OffsetDateTime.now(), OffsetDateTime.now());
        Sale sale = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "DRAFT",
                null, 7L, LocalDate.of(2026, 8, 22), OffsetDateTime.now(),
                new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("100.00"), "INR", null, "client-1", 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of());
        when(saleRepository.findById(90L, 42L)).thenReturn(Optional.of(sale));
        when(sessionRepository.findByIdAndStoreId(20L, 100L)).thenReturn(Optional.of(session));
        SaleService service = new SaleService(saleRepository, saleTaxRepository, saleNumberRepository, outboxRepository, salePriceRepository, sessionRepository, movementRepository,
                inventoryMovementService, auditLogWriter, mapper(), paymentPortProvider, saleFailureStateService);

        assertThatThrownBy(() -> service.complete(90L, new SaleDto.CompletionRequest(0L, List.of(
                new SaleDto.PaymentAllocationRequest(1L, new BigDecimal("100.00"), null, null,
                        "SUCCESS", null, null)))))
                .isInstanceOf(SaleExceptions.SessionClosed.class);
        verify(paymentPortProvider, never()).getIfAvailable();
    }

    @Test
    void voidReleasesReservedStockAndMarksSaleVoided() {
        CurrentUserContext.set(7L, 42L);
        Register register = new Register(10L, 100L, null, "REG-1", "Counter", 500L,
                null, null, null, true, OffsetDateTime.now(), OffsetDateTime.now());
        RegisterSession session = new RegisterSession(20L, 10L, register, 7L, null, null, null,
                OffsetDateTime.now(), null, BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "OPEN", LocalDate.of(2026, 8, 22), OffsetDateTime.now(), OffsetDateTime.now());
        SaleLine line = new SaleLine(
                41L, 90L, 1, 30L, null, null, 40L, "890",
                new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("50.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"),
                BigDecimal.ZERO, new BigDecimal("104.50"), new BigDecimal("60.00"),
                new BigDecimal("40.00"), OffsetDateTime.now());
        Sale sale = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "DRAFT",
                null, 7L, LocalDate.of(2026, 8, 22), OffsetDateTime.now(),
                new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                new BigDecimal("104.50"), "INR", null, "client-1", 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of(line));
        Sale voided = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "VOIDED",
                null, 7L, sale.getBusinessDate(), sale.getSoldAt(), sale.getSubtotal(), sale.getDiscountAmount(),
                sale.getTaxAmount(), sale.getRoundingAmount(), sale.getGrandTotal(), sale.getCurrency(), null,
                sale.getIdempotencyKey(), 1L, sale.getCreatedAt(), OffsetDateTime.now(), List.of(line));
        when(saleRepository.findById(90L, 42L)).thenReturn(Optional.of(sale));
        when(sessionRepository.findByIdAndStoreId(20L, 100L)).thenReturn(Optional.of(session));
        when(saleRepository.updateStatus(eq(90L), eq(42L), eq("VOIDED"), eq(0L), any()))
                .thenReturn(Optional.of(voided));
        SaleService service = new SaleService(saleRepository, saleTaxRepository, saleNumberRepository, outboxRepository, salePriceRepository, sessionRepository, movementRepository,
                inventoryMovementService, auditLogWriter, mapper(), paymentPortProvider, saleFailureStateService);

        SaleDto.SaleResponse response = service.voidSale(90L, new SaleDto.VoidRequest("Cashier error", 0L));

        assertThat(response.status()).isEqualTo("VOIDED");
        verify(inventoryMovementService).releaseReservation(eq(500L), eq(30L),
                isNull(), eq(40L), eq(new BigDecimal("2")));
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("SALE"), eq(90L), eq("VOID"),
                any(String.class), any(String.class));
    }
}
