package com.none.erp.inventory.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.inventory.application.dto.InventoryDto;
import com.none.erp.inventory.domain.exception.InventoryExceptions;
import com.none.erp.inventory.domain.model.InventoryBalance;
import com.none.erp.inventory.domain.model.InventoryMovement;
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
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InventoryMovementServiceTest {

    @Mock
    private InventoryMovementRepository movementRepository;

    @Mock
    private InventoryBalanceRepository balanceRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private InventoryMovementService movementService;

    @BeforeEach
    void setUp() {
        movementService = new InventoryMovementService(
                movementRepository,
                balanceRepository,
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
    void postsPositiveMovementAndCreatesInitialBalance() {
        InventoryScope scope = scope(false);
        InventoryBalance createdBalance = balance(50L, BigDecimal.valueOf(5), 0L);
        InventoryMovement savedMovement = movement(100L, BigDecimal.valueOf(5));

        stubValidScope(scope);
        when(movementRepository.findByIdempotencyKey("in-1", 42L))
                .thenReturn(Optional.empty());
        when(balanceRepository.findByKey(scope)).thenReturn(Optional.empty());
        when(balanceRepository.create(any(InventoryBalance.class)))
                .thenReturn(Optional.of(createdBalance));
        when(movementRepository.create(any(InventoryMovement.class)))
                .thenReturn(savedMovement);

        InventoryDto.PostMovementResponse response = movementService.post(request("in-1", "IN", 5));

        assertThat(response.movement().id()).isEqualTo(100L);
        assertThat(response.balance().id()).isEqualTo(50L);
        assertThat(response.balance().quantity()).isEqualByComparingTo("5");
        verify(balanceRepository).lockScope(scope);
        verify(movementRepository).lockIdempotencyKey(42L, "in-1");
        verify(auditLogWriter, times(2)).write(
                eq(42L),
                eq(7L),
                any(String.class),
                any(Long.class),
                any(String.class),
                eq(null),
                any(String.class)
        );
    }

    @Test
    void rejectsUnsupportedMovementTypeBeforeTouchingInventoryReferences() {
        assertThatThrownBy(() -> movementService.post(request("invalid-1", "RECEIVING", 1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Unsupported movement type");

        verify(movementRepository, never()).warehouseExists(any(), any());
    }

    @Test
    void rejectsWorkflowManagedMovementTypesOnThePublicPostingPath() {
        assertThatThrownBy(() -> movementService.post(request("adj-1", "ADJUSTMENT", 1)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("managed by a dedicated workflow");

        verify(movementRepository, never()).warehouseExists(any(), any());
    }

    @Test
    void acceptsWorkflowManagedMovementTypesOnTheInternalWorkflowPath() {
        InventoryScope scope = scope(false);
        InventoryBalance createdBalance = balance(50L, BigDecimal.valueOf(5), 0L);
        InventoryMovement savedMovement = movement(100L, BigDecimal.valueOf(5), null, "ADJUSTMENT");

        stubValidScope(scope);
        when(movementRepository.findByIdempotencyKey("adj-1", 42L))
                .thenReturn(Optional.empty());
        when(balanceRepository.findByKey(scope)).thenReturn(Optional.empty());
        when(balanceRepository.create(any(InventoryBalance.class)))
                .thenReturn(Optional.of(createdBalance));
        when(movementRepository.create(any(InventoryMovement.class)))
                .thenReturn(savedMovement);

        InventoryDto.PostMovementResponse response = movementService.postForWorkflow(
                request("adj-1", "ADJUSTMENT", 5), 42L);

        assertThat(response.movement().movementType()).isEqualTo("ADJUSTMENT");
        assertThat(response.movement().id()).isEqualTo(100L);
        verify(movementRepository).lockIdempotencyKey(42L, "adj-1");
        verify(balanceRepository).lockScope(scope);
    }

    @Test
    void rejectsFutureOccurredAtOnThePublicPostingPath() {
        assertThatThrownBy(() -> movementService.post(
                request("future-1", "IN", 5, OffsetDateTime.now().plusHours(1))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be in the future");

        verify(movementRepository, never()).warehouseExists(any(), any());
    }

    @Test
    void rejectsBackdatedOccurredAtBeyondTheConfiguredWindow() {
        assertThatThrownBy(() -> movementService.post(
                request("old-1", "IN", 5, OffsetDateTime.now().minusDays(8))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("more than 7 days in the past");

        verify(movementRepository, never()).warehouseExists(any(), any());
    }

    @Test
    void replaysSameIdempotentMovementWithoutChangingBalanceAgain() {
        InventoryScope scope = scope(false);
        InventoryMovement existing = movement(100L, BigDecimal.valueOf(-2));
        InventoryBalance current = balance(50L, BigDecimal.valueOf(8), 1L);

        stubValidScope(scope);
        when(movementRepository.findByIdempotencyKey("sale-1", 42L))
                .thenReturn(Optional.of(existing));
        when(balanceRepository.findByKey(scope)).thenReturn(Optional.of(current));

        InventoryDto.PostMovementResponse response = movementService.post(request("sale-1", "SALE", -2));

        assertThat(response.movement().id()).isEqualTo(100L);
        assertThat(response.balance().quantity()).isEqualByComparingTo("8");
        verify(balanceRepository, never()).applyDelta(any(), any(), any(), any(), any(Boolean.TYPE));
        verify(balanceRepository, never()).create(any(InventoryBalance.class));
        verify(movementRepository, never()).create(any(InventoryMovement.class));
        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void reversesMovementWithCompensatingQuantityAndLineage() {
        InventoryScope scope = scope(false);
        InventoryMovement original = movement(100L, BigDecimal.valueOf(-2));
        InventoryMovement savedReversal = movement(101L, BigDecimal.valueOf(2), 100L, "REVERSAL");
        InventoryBalance current = balance(50L, BigDecimal.valueOf(5), 1L);
        InventoryBalance updated = balance(50L, BigDecimal.valueOf(7), 2L);

        when(movementRepository.findById(100L, 42L)).thenReturn(Optional.of(original));
        when(movementRepository.findByIdempotencyKey("reverse-1", 42L))
                .thenReturn(Optional.empty());
        when(movementRepository.findReversalOf(100L, 42L)).thenReturn(Optional.empty());
        when(movementRepository.findScope(10L, 20L, null, 30L, 42L))
                .thenReturn(Optional.of(scope));
        when(balanceRepository.findByKey(scope)).thenReturn(Optional.of(current));
        when(balanceRepository.applyDelta(
                any(InventoryBalance.class),
                eq(BigDecimal.valueOf(2)),
                eq(42L),
                eq(1L),
                eq(false)
        )).thenReturn(Optional.of(updated));
        when(movementRepository.create(any(InventoryMovement.class)))
                .thenReturn(savedReversal);

        InventoryDto.PostMovementResponse response = movementService.reverse(
                100L,
                new InventoryDto.ReversalRequest(
                        "reverse-1",
                        null
                )
        );

        assertThat(response.movement().movementType()).isEqualTo("REVERSAL");
        assertThat(response.movement().quantity()).isEqualByComparingTo("2");
        assertThat(response.movement().reversalOfMovementId()).isEqualTo(100L);
        assertThat(response.balance().quantity()).isEqualByComparingTo("7");
        verify(balanceRepository).lockScope(scope);
        verify(auditLogWriter, times(2)).write(
                eq(42L),
                eq(7L),
                any(String.class),
                any(Long.class),
                any(String.class),
                any(),
                any(String.class)
        );
    }

    @Test
    void replaysAnExistingReversalWithoutChangingStockAgain() {
        InventoryScope scope = scope(false);
        InventoryMovement original = movement(100L, BigDecimal.valueOf(-2));
        InventoryMovement existingReversal = movement(101L, BigDecimal.valueOf(2), 100L, "REVERSAL");
        InventoryBalance current = balance(50L, BigDecimal.valueOf(7), 2L);

        when(movementRepository.findById(100L, 42L)).thenReturn(Optional.of(original));
        when(movementRepository.findByIdempotencyKey("reverse-1", 42L))
                .thenReturn(Optional.of(existingReversal));
        when(movementRepository.findScope(10L, 20L, null, 30L, 42L))
                .thenReturn(Optional.of(scope));
        when(balanceRepository.findByKey(scope)).thenReturn(Optional.of(current));

        InventoryDto.PostMovementResponse response = movementService.reverse(
                100L,
                new InventoryDto.ReversalRequest("reverse-1", null)
        );

        assertThat(response.movement().id()).isEqualTo(101L);
        assertThat(response.balance().quantity()).isEqualByComparingTo("7");
        verify(balanceRepository, never()).applyDelta(any(), any(), any(), any(), any(Boolean.TYPE));
        verify(movementRepository, never()).create(any(InventoryMovement.class));
        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void rejectsASecondReversalWithAnotherIdempotencyKey() {
        InventoryScope scope = scope(false);
        InventoryMovement original = movement(100L, BigDecimal.valueOf(-2));
        InventoryMovement existingReversal = movement(101L, BigDecimal.valueOf(2), 100L, "REVERSAL");

        when(movementRepository.findById(100L, 42L)).thenReturn(Optional.of(original));
        when(movementRepository.findScope(10L, 20L, null, 30L, 42L))
                .thenReturn(Optional.of(scope));
        when(movementRepository.findByIdempotencyKey("reverse-2", 42L))
                .thenReturn(Optional.empty());
        when(movementRepository.findReversalOf(100L, 42L))
                .thenReturn(Optional.of(existingReversal));

        assertThatThrownBy(() -> movementService.reverse(
                100L,
                new InventoryDto.ReversalRequest("reverse-2", null)
        )).isInstanceOf(InventoryExceptions.AlreadyReversed.class);
    }

    @Test
    void rejectsReversingACompensatingMovement() {
        InventoryMovement reversal = movement(101L, BigDecimal.valueOf(2), 100L, "REVERSAL");
        when(movementRepository.findById(101L, 42L)).thenReturn(Optional.of(reversal));

        assertThatThrownBy(() -> movementService.reverse(
                101L,
                new InventoryDto.ReversalRequest("reverse-3", null)
        )).isInstanceOf(InventoryExceptions.InvalidReversal.class);
    }

    @Test
    void rejectsDecreaseThatWouldCreateNegativeStock() {
        InventoryScope scope = scope(false);
        InventoryBalance current = balance(50L, BigDecimal.valueOf(2), 1L);

        stubValidScope(scope);
        when(movementRepository.findByIdempotencyKey("sale-1", 42L))
                .thenReturn(Optional.empty());
        when(balanceRepository.findByKey(scope)).thenReturn(Optional.of(current));

        assertThatThrownBy(() -> movementService.post(request("sale-1", "SALE", -3)))
                .isInstanceOf(InventoryExceptions.InsufficientStock.class);

        verify(balanceRepository, never()).applyDelta(any(), any(), any(), any(), any(Boolean.TYPE));
        verify(movementRepository, never()).create(any(InventoryMovement.class));
    }

    private void stubValidScope(InventoryScope scope) {
        when(movementRepository.warehouseExists(10L, 42L)).thenReturn(true);
        when(movementRepository.productExists(20L, 42L)).thenReturn(true);
        when(movementRepository.productUnitBelongsToProduct(30L, 20L, 42L)).thenReturn(true);
        when(movementRepository.findScope(10L, 20L, null, 30L, 42L))
                .thenReturn(Optional.of(scope));
    }

    private InventoryDto.CreateMovementRequest request(String key, String type, int quantity) {
        return request(key, type, quantity, null);
    }

    private InventoryDto.CreateMovementRequest request(String key, String type, int quantity, OffsetDateTime occurredAt) {
        return new InventoryDto.CreateMovementRequest(
                10L,
                20L,
                null,
                30L,
                type,
                BigDecimal.valueOf(quantity),
                BigDecimal.TEN,
                "SALE",
                900L,
                occurredAt,
                key
        );
    }

    private InventoryScope scope(boolean allowNegative) {
        return new InventoryScope(42L, 5L, 10L, 20L, null, 30L, allowNegative);
    }

    private InventoryBalance balance(Long id, BigDecimal quantity, Long version) {
        OffsetDateTime now = OffsetDateTime.parse("2026-08-20T10:00:00Z");
        return new InventoryBalance(
                id,
                10L,
                20L,
                null,
                30L,
                quantity,
                BigDecimal.ZERO,
                version,
                now
        );
    }

    private InventoryMovement movement(Long id, BigDecimal quantity) {
        return movement(id, quantity, null, "SALE");
    }

    private InventoryMovement movement(
            Long id,
            BigDecimal quantity,
            Long reversalOfMovementId,
            String movementType
    ) {
        OffsetDateTime now = OffsetDateTime.parse("2026-08-20T10:00:00Z");
        return new InventoryMovement(
                id,
                42L,
                5L,
                10L,
                20L,
                null,
                30L,
                movementType,
                quantity,
                BigDecimal.TEN,
                "SALE",
                900L,
                reversalOfMovementId,
                now,
                id == 101L ? "reverse-1" : "sale-1",
                now
        );
    }
}
