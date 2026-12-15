package com.none.erp.transfer.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.inventory.domain.repository.InventoryMovementRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.transfer.application.dto.StockTransferDto;
import com.none.erp.transfer.domain.exception.StockTransferExceptions;
import com.none.erp.transfer.domain.model.StockTransfer;
import com.none.erp.transfer.domain.model.StockTransferLine;
import com.none.erp.transfer.domain.repository.StockTransferRepository;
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

    @Mock
    private com.none.erp.outbox.application.OutboxEventAppender outboxEventAppender;

    private StockTransferService transferService;

    @BeforeEach
    void setUp() {
        transferService = new StockTransferService(
                transferRepository,
                movementRepository,
                inventoryMovementService,
                auditLogWriter,
                new ObjectMapper(),
                outboxEventAppender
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
                        null,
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
    void rejectsIntraBranchTransferWhenWarehousesBelongToDifferentStores() {
        // Legacy mode (toStoreId omitted): warehouses of different stores are rejected.
        when(transferRepository.findStoreIdForWarehouse(100L, 42L)).thenReturn(5L);
        when(transferRepository.findStoreIdForWarehouse(101L, 42L)).thenReturn(6L);

        assertThatThrownBy(() -> transferService.create(
                new StockTransferDto.CreateRequest(
                        100L,
                        101L,
                        null,
                        "TR-XB-1",
                        List.of(new StockTransferDto.LineRequest(
                                20L,
                                null,
                                30L,
                                BigDecimal.ONE
                        ))
                )
        )).isInstanceOf(StockTransferExceptions.DifferentStores.class);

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

    @Test
    void createsCrossBranchTransferBetweenTwoBranchesOfTheOrganization() {
        // Branch-to-branch: source branch 5, destination branch 6.
        when(transferRepository.findStoreIdForWarehouse(100L, 42L)).thenReturn(5L);
        when(transferRepository.findStoreIdForWarehouse(200L, 42L)).thenReturn(6L);
        when(transferRepository.create(any())).thenAnswer(invocation -> {
            StockTransfer draft = invocation.getArgument(0);
            return Optional.of(new StockTransfer(
                    10L,
                    draft.getStoreId(),
                    draft.getToStoreId(),
                    draft.getFromWarehouseId(),
                    draft.getToWarehouseId(),
                    draft.getTransferNo(),
                    draft.getStatus(),
                    draft.getShippedAt(),
                    draft.getReceivedAt(),
                    draft.getVersion(),
                    draft.getCreatedAt(),
                    draft.getUpdatedAt(),
                    List.of()
            ));
        });
        when(transferRepository.findById(10L, 42L)).thenReturn(Optional.of(
                new StockTransfer(
                        10L,
                        5L,
                        6L,
                        100L,
                        200L,
                        "TR-XB-2",
                        "DRAFT",
                        null,
                        null,
                        0L,
                        OffsetDateTime.now(),
                        OffsetDateTime.now(),
                        List.of(new StockTransferLine(
                                1L,
                                10L,
                                20L,
                                null,
                                30L,
                                BigDecimal.ONE
                        ))
                )
        ));
        when(movementRepository.productExists(20L, 42L)).thenReturn(true);
        when(movementRepository.productUnitBelongsToProduct(30L, 20L, 42L)).thenReturn(true);

        StockTransferDto.Response response = transferService.create(
                new StockTransferDto.CreateRequest(
                        100L,
                        200L,
                        6L,
                        "TR-XB-2",
                        List.of(new StockTransferDto.LineRequest(
                                20L,
                                null,
                                30L,
                                BigDecimal.ONE
                        ))
                )
        );

        org.assertj.core.api.Assertions.assertThat(response.storeId()).isEqualTo(5L);
        org.assertj.core.api.Assertions.assertThat(response.toStoreId()).isEqualTo(6L);
        org.assertj.core.api.Assertions.assertThat(response.toWarehouseId()).isEqualTo(200L);
    }

    @Test
    void rejectsCrossBranchTransferWhenDestinationWarehouseIsNotInDestinationBranch() {
        when(transferRepository.findStoreIdForWarehouse(100L, 42L)).thenReturn(5L);
        when(transferRepository.findStoreIdForWarehouse(101L, 42L)).thenReturn(5L);

        assertThatThrownBy(() -> transferService.create(
                new StockTransferDto.CreateRequest(
                        100L,
                        101L,
                        6L,
                        "TR-XB-3",
                        List.of(new StockTransferDto.LineRequest(
                                20L,
                                null,
                                30L,
                                BigDecimal.ONE
                        ))
                )
        )).isInstanceOf(StockTransferExceptions.DestinationStoreMismatch.class);

        verify(transferRepository, never()).create(any());
    }

    @Test
    void rejectsCrossBranchTransferWhenDestinationBranchEqualsSourceBranch() {
        when(transferRepository.findStoreIdForWarehouse(100L, 42L)).thenReturn(5L);
        when(transferRepository.findStoreIdForWarehouse(101L, 42L)).thenReturn(5L);

        assertThatThrownBy(() -> transferService.create(
                new StockTransferDto.CreateRequest(
                        100L,
                        101L,
                        5L,
                        "TR-XB-4",
                        List.of(new StockTransferDto.LineRequest(
                                20L,
                                null,
                                30L,
                                BigDecimal.ONE
                        ))
                )
        )).isInstanceOf(StockTransferExceptions.BranchTransferSameStore.class);

        verify(transferRepository, never()).create(any());
    }

    private StockTransfer transfer(String status, Long version) {
        OffsetDateTime now = OffsetDateTime.parse("2026-08-20T10:00:00Z");
        return new StockTransfer(
                10L,
                5L,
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
