package com.ruledbooks.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.inventory.application.service.InventoryMovementService;
import com.ruledbooks.erp.register.domain.model.Register;
import com.ruledbooks.erp.register.domain.model.RegisterSession;
import com.ruledbooks.erp.register.domain.repository.RegisterSessionRepository;
import com.ruledbooks.erp.sale.application.dto.SaleDto;
import com.ruledbooks.erp.sale.domain.exception.SaleExceptions;
import com.ruledbooks.erp.sale.domain.model.Sale;
import com.ruledbooks.erp.sale.domain.model.SaleLine;
import com.ruledbooks.erp.sale.domain.model.SaleReturn;
import com.ruledbooks.erp.sale.domain.model.SaleReturnLine;
import com.ruledbooks.erp.sale.domain.repository.SaleOutboxRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleRepository;
import com.ruledbooks.erp.sale.domain.repository.SaleReturnRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleReturnServiceTest {
    private static ObjectMapper mapper() { return new ObjectMapper().findAndRegisterModules(); }

    @Mock private SaleRepository saleRepository;
    @Mock private SaleReturnRepository returnRepository;
    @Mock private RegisterSessionRepository sessionRepository;
    @Mock private ObjectProvider<SalePaymentPort> paymentPortProvider;
    @Mock private SalePaymentPort paymentPort;
    @Mock private InventoryMovementService inventoryMovementService;
    @Mock private SaleOutboxRepository outboxRepository;
    @Mock private AuditLogWriter auditLogWriter;

    @AfterEach
    void clearContext() { CurrentUserContext.clear(); }

    @Test
    void createsPartialReturnWithOriginalLineValueAndRestocksImmediately() {
        CurrentUserContext.set(7L, 42L);
        OffsetDateTime now = OffsetDateTime.now();
        Register register = new Register(10L, 100L, null, "REG-1", "Counter", 500L,
                null, null, null, true, now, now);
        RegisterSession session = new RegisterSession(20L, 10L, register, 7L, null, null, null,
                now, null, BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                "CLOSED", LocalDate.of(2026, 8, 22), now, now);
        SaleLine line = new SaleLine(41L, 90L, 1, 30L, null, 300L, 40L, "890",
                new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("50.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"),
                BigDecimal.ZERO, new BigDecimal("100.00"), new BigDecimal("60.00"),
                new BigDecimal("40.00"), now);
        Sale sale = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "COMPLETED",
                null, 7L, LocalDate.of(2026, 8, 22), now, new BigDecimal("100.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.00"), "INR", null, "sale-1", 1L,
                now, now, List.of(line));
        when(returnRepository.findByIdempotencyKey("return-1", 42L)).thenReturn(Optional.empty());
        when(saleRepository.findById(90L, 42L)).thenReturn(Optional.of(sale));
        when(returnRepository.returnedQuantity(41L, 42L)).thenReturn(BigDecimal.ZERO);
        when(returnRepository.returnedRefundAmount(41L, 42L)).thenReturn(BigDecimal.ZERO);
        when(sessionRepository.findByIdAndStoreId(20L, 100L)).thenReturn(Optional.of(session));
        when(paymentPortProvider.getIfAvailable()).thenReturn(paymentPort);
        when(paymentPort.paymentMethodType(42L, 1L)).thenReturn("CARD");
        when(paymentPort.refund(eq(42L), eq(90L), eq("INR"), eq(new BigDecimal("50.00")), eq(1L), eq("Customer return"), startsWith("REF-")))
                .thenReturn(new SalePaymentPort.PaymentRefundResult(true, "Refund completed"));
        when(returnRepository.create(any(SaleReturn.class))).thenAnswer(invocation -> {
            SaleReturn input = invocation.getArgument(0);
            SaleReturnLine inputLine = input.getLines().get(0);
            SaleReturnLine savedLine = new SaleReturnLine(501L, 101L, inputLine.originalSaleLineId(),
                    inputLine.productId(), inputLine.productBatchId(), inputLine.productUnitId(),
                    inputLine.quantity(), inputLine.refundAmount(), inputLine.createdAt());
            return new SaleReturn(101L, input.getOrganizationId(), input.getSaleId(), input.getReturnNo(),
                    input.getReason(), input.getStatus(), input.getReturnedAt(), input.getCreatedAt(),
                    input.getIdempotencyKey(), input.getRefundAmount(), List.of(savedLine));
        });

        SaleReturnService service = new SaleReturnService(saleRepository, returnRepository, sessionRepository,
                paymentPortProvider, inventoryMovementService, outboxRepository, auditLogWriter, mapper());

        SaleDto.ReturnResponse response = service.create(90L, new SaleDto.CreateReturnRequest(
                "return-1", "Customer return", 1L,
                List.of(new SaleDto.ReturnLineRequest(41L, new BigDecimal("1")))));

        assertThat(response.id()).isEqualTo(101L);
        assertThat(response.refundAmount()).isEqualByComparingTo("50.00");
        verify(inventoryMovementService).post(any());
        verify(outboxRepository).append(eq(42L), eq("SALE_RETURN"), eq(101L), eq("SALE_RETURNED"), eq(1), any(String.class), any());
        InOrder inOrder = inOrder(paymentPort, returnRepository);
        inOrder.verify(paymentPort).refund(eq(42L), eq(90L), eq("INR"), eq(new BigDecimal("50.00")),
                eq(1L), eq("Customer return"), startsWith("REF-"));
        inOrder.verify(returnRepository).create(any(SaleReturn.class));
    }

    @Test
    void returnsExistingReturnForRepeatedIdempotencyKey() {
        CurrentUserContext.set(7L, 42L);
        OffsetDateTime now = OffsetDateTime.now();
        SaleReturn existing = new SaleReturn(101L, 42L, 90L, "RT-EXISTING", "Customer return",
                "COMPLETED", now, now, "return-1", new BigDecimal("50.00"),
                List.of(new SaleReturnLine(501L, 101L, 41L, 30L, 300L, 40L,
                        new BigDecimal("1"), new BigDecimal("50.00"), now)));
        when(returnRepository.findByIdempotencyKey("return-1", 42L)).thenReturn(Optional.of(existing));

        SaleReturnService service = new SaleReturnService(saleRepository, returnRepository, sessionRepository,
                paymentPortProvider, inventoryMovementService, outboxRepository, auditLogWriter, mapper());

        SaleDto.ReturnResponse response = service.create(90L, new SaleDto.CreateReturnRequest(
                "return-1", "Duplicate request", 1L,
                List.of(new SaleDto.ReturnLineRequest(41L, new BigDecimal("1")))));

        assertThat(response.id()).isEqualTo(101L);
        assertThat(response.returnNo()).isEqualTo("RT-EXISTING");
        verify(saleRepository, never()).lockForUpdate(any(), any());
        verify(paymentPortProvider, never()).getIfAvailable();
        verify(returnRepository, never()).create(any());
    }

    @Test
    void rejectsReturnWhenTotalReturnedQuantityWouldExceedOriginalSaleQuantity() {
        CurrentUserContext.set(7L, 42L);
        OffsetDateTime now = OffsetDateTime.now();
        SaleLine line = new SaleLine(41L, 90L, 1, 30L, null, 300L, 40L, "890",
                new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("50.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"),
                BigDecimal.ZERO, new BigDecimal("100.00"), new BigDecimal("60.00"),
                new BigDecimal("40.00"), now);
        Sale sale = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "COMPLETED",
                null, 7L, LocalDate.of(2026, 8, 22), now, new BigDecimal("100.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.00"), "INR", null, "sale-1", 1L,
                now, now, List.of(line));
        when(returnRepository.findByIdempotencyKey("return-2", 42L)).thenReturn(Optional.empty());
        when(saleRepository.findById(90L, 42L)).thenReturn(Optional.of(sale));
        when(returnRepository.returnedQuantity(41L, 42L)).thenReturn(new BigDecimal("1.5"));

        SaleReturnService service = new SaleReturnService(saleRepository, returnRepository, sessionRepository,
                paymentPortProvider, inventoryMovementService, outboxRepository, auditLogWriter, mapper());

        assertThatThrownBy(() -> service.create(90L, new SaleDto.CreateReturnRequest(
                "return-2", "Too much", 1L,
                List.of(new SaleDto.ReturnLineRequest(41L, new BigDecimal("1"))))))
                .isInstanceOf(SaleExceptions.Conflict.class)
                .hasMessageContaining("exceeds original quantity");
    }

    @Test
    void zeroRefundSkipsPaymentIntegrationCompletely() {
        CurrentUserContext.set(7L, 42L);
        OffsetDateTime now = OffsetDateTime.now();
        SaleLine line = new SaleLine(41L, 90L, 1, 30L, null, 300L, 40L, "890",
                new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("50.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("100.00"),
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("60.00"),
                new BigDecimal("-60.00"), now);
        Sale sale = new Sale(90L, 42L, 100L, 10L, 20L, "SL-1", "REGULAR", "COMPLETED",
                null, 7L, LocalDate.of(2026, 8, 22), now, new BigDecimal("100.00"), BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("100.00"), "INR", null, "sale-1", 1L,
                now, now, List.of(line));
        when(returnRepository.findByIdempotencyKey("return-3", 42L)).thenReturn(Optional.empty());
        when(saleRepository.findById(90L, 42L)).thenReturn(Optional.of(sale));
        when(returnRepository.returnedQuantity(41L, 42L)).thenReturn(BigDecimal.ZERO);
        when(returnRepository.returnedRefundAmount(41L, 42L)).thenReturn(BigDecimal.ZERO);
        when(sessionRepository.findByIdAndStoreId(20L, 100L)).thenReturn(Optional.of(
                new RegisterSession(20L, 10L,
                        new Register(10L, 100L, null, "REG-1", "Counter", 500L,
                                null, null, null, true, now, now),
                        7L, null, null, null, now, null, BigDecimal.ZERO, BigDecimal.ZERO, null, null,
                        "CLOSED", LocalDate.of(2026, 8, 22), now, now)));
        when(returnRepository.create(any(SaleReturn.class))).thenAnswer(invocation -> {
            SaleReturn input = invocation.getArgument(0);
            return new SaleReturn(102L, input.getOrganizationId(), input.getSaleId(), input.getReturnNo(),
                    input.getReason(), input.getStatus(), input.getReturnedAt(), input.getCreatedAt(),
                    input.getIdempotencyKey(), input.getRefundAmount(), input.getLines());
        });

        SaleReturnService service = new SaleReturnService(saleRepository, returnRepository, sessionRepository,
                paymentPortProvider, inventoryMovementService, outboxRepository, auditLogWriter, mapper());

        SaleDto.ReturnResponse response = service.create(90L, new SaleDto.CreateReturnRequest(
                "return-3", "Goodwill", 1L,
                List.of(new SaleDto.ReturnLineRequest(41L, new BigDecimal("1")))));

        assertThat(response.refundAmount()).isEqualByComparingTo("0");
        verify(paymentPortProvider, never()).getIfAvailable();
        verify(inventoryMovementService).post(any());
    }
}
