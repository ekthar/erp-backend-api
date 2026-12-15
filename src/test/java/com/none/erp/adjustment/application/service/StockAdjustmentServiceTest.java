package com.none.erp.adjustment.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.adjustment.application.dto.StockAdjustmentDto;
import com.none.erp.adjustment.domain.exception.StockAdjustmentExceptions;
import com.none.erp.adjustment.domain.model.StockAdjustment;
import com.none.erp.adjustment.domain.model.StockAdjustmentLine;
import com.none.erp.adjustment.domain.repository.StockAdjustmentRepository;
import com.none.erp.inventory.application.service.InventoryMovementService;
import com.none.erp.inventory.domain.model.InventoryBalance;
import com.none.erp.inventory.domain.model.InventoryScope;
import com.none.erp.inventory.domain.repository.InventoryBalanceRepository;
import com.none.erp.inventory.domain.repository.InventoryMovementRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StockAdjustmentServiceTest {

    @Mock
    private StockAdjustmentRepository adjustmentRepository;

    @Mock
    private InventoryMovementRepository movementRepository;

    @Mock
    private InventoryBalanceRepository balanceRepository;

    @Mock
    private InventoryMovementService inventoryMovementService;

    @Mock
    private AuditLogWriter auditLogWriter;

    @Mock
    private com.none.erp.outbox.application.OutboxEventAppender outboxEventAppender;

    private StockAdjustmentService adjustmentService;

    @BeforeEach
    void setUp() {
        adjustmentService = new StockAdjustmentService(
                adjustmentRepository,
                movementRepository,
                balanceRepository,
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
    void rejectsApprovalWhenAdjustmentHasNoVariance() {
        StockAdjustment draft = adjustment(
                "DRAFT",
                List.of(line(BigDecimal.ZERO)),
                2L
        );
        when(adjustmentRepository.findById(10L, 42L)).thenReturn(Optional.of(draft));
        when(movementRepository.findScope(100L, 20L, null, 30L, 42L))
                .thenReturn(Optional.of(scope()));
        when(balanceRepository.findByKey(scope()))
                .thenReturn(Optional.of(balance(BigDecimal.TEN)));

        assertThatThrownBy(() -> adjustmentService.approve(
                10L,
                new StockAdjustmentDto.ApprovalRequest(2L)
        )).isInstanceOf(StockAdjustmentExceptions.EmptyVariance.class);

        verify(inventoryMovementService, never()).post(any());
        verify(adjustmentRepository, never()).approve(any(), any(), any(), any(), any());
    }

    @Test
    void rejectsUpdateAfterApproval() {
        StockAdjustment approved = adjustment("APPROVED", List.of(line(BigDecimal.ONE)), 3L);
        when(adjustmentRepository.findById(10L, 42L)).thenReturn(Optional.of(approved));

        assertThatThrownBy(() -> adjustmentService.update(
                10L,
                new StockAdjustmentDto.UpdateRequest(
                        "Changed reason",
                        List.of(new StockAdjustmentDto.LineRequest(
                                20L,
                                null,
                                30L,
                                BigDecimal.ONE,
                                BigDecimal.TEN
                        )),
                        3L
                )
        )).isInstanceOf(StockAdjustmentExceptions.InvalidState.class);

        verify(adjustmentRepository, never()).updateDraft(any(), any(), any());
    }

    private StockAdjustment adjustment(
            String status,
            List<StockAdjustmentLine> lines,
            Long version
    ) {
        OffsetDateTime now = OffsetDateTime.parse("2026-08-20T10:00:00Z");
        return new StockAdjustment(
                10L,
                5L,
                100L,
                "ADJ-1",
                "Cycle count",
                status,
                7L,
                "APPROVED".equals(status) ? 7L : null,
                version,
                now,
                now,
                lines
        );
    }

    private StockAdjustmentLine line(BigDecimal variance) {
        return new StockAdjustmentLine(
                1L,
                10L,
                20L,
                null,
                30L,
                BigDecimal.TEN,
                BigDecimal.TEN.add(variance),
                variance,
                BigDecimal.TEN
        );
    }

    private InventoryScope scope() {
        return new InventoryScope(42L, 5L, 100L, 20L, null, 30L, true);
    }

    private InventoryBalance balance(BigDecimal quantity) {
        return new InventoryBalance(
                1L,
                100L,
                20L,
                null,
                30L,
                quantity,
                BigDecimal.ZERO,
                0L,
                OffsetDateTime.parse("2026-08-20T10:00:00Z")
        );
    }
}
