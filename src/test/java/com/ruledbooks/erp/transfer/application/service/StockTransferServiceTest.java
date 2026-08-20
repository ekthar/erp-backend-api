package com.ruledbooks.erp.transfer.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.inventory.application.service.InventoryMovementService;
import com.ruledbooks.erp.inventory.domain.repository.InventoryMovementRepository;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import com.ruledbooks.erp.transfer.application.dto.StockTransferDto;
import com.ruledbooks.erp.transfer.domain.exception.StockTransferExceptions;
import com.ruledbooks.erp.transfer.domain.model.StockTransfer;
import com.ruledbooks.erp.transfer.domain.model.StockTransferLine;
import com.ruledbooks.erp.transfer.domain.repository.StockTransferRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockTransferServiceTest {

    @Mock
    private StockTransferRepository transferRepository;

    @Mock
    private InventoryMovementRepository movementRepository;

    @Mock
    private InventoryMovementService inventoryMovementService;

    @Mock
    private AuditLogWriter auditLogWriter;

    private StockTransferService transferService;

    @BeforeEach
    void setUp() {
        transferService = new StockTransferService(
                transferRepository,
                movementRepository,
                inventoryMovementService,
                auditLogWriter,
                new ObjectMapper()
        );
        CurrentUserContext.set(7L, 42L);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void rejectsTransferBetweenTheSameWarehouse() {
        assertThatThrownBy(() -> transferService.create(
                new StockTransferDto.CreateRequest(
                        10L,
                        10L,
                        "TR-1",
                        List.of(new StockTransferDto.LineRequest(
                                20L,
                                null,
                                30L,
                                BigDecimal.ONE
                        ))
                )
        )).isInstanceOf(StockTransferExceptions.SameWarehouse.class);

        verify(transferRepository, never()).create(any());
    }

    @Test
    void rejectsShippingWhenTransferIsNotDraft() {
        StockTransfer received = transfer("RECEIVED", 3L);
        when(transferRepository.findById(10L, 42L)).thenReturn(Optional.of(received));

        assertThatThrownBy(() -> transferService.ship(
                10L,
                new StockTransferDto.LifecycleRequest(3L)
        )).isInstanceOf(StockTransferExceptions.InvalidState.class);

        verify(inventoryMovementService, never()).post(any());
        verify(transferRepository, never()).markShipped(any(), any(), any(), any());
    }

    private StockTransfer transfer(String status, Long version) {
        OffsetDateTime now = OffsetDateTime.parse("2026-08-20T10:00:00Z");
        return new StockTransfer(
                10L,
                5L,
                100L,
                101L,
                "TR-1",
                status,
                "SHIPPED".equals(status) ? now : null,
                "RECEIVED".equals(status) ? now : null,
                version,
                now,
                now,
                List.of(new StockTransferLine(
                        1L,
                        10L,
                        20L,
                        null,
                        30L,
                        BigDecimal.ONE
                ))
        );
    }
}
