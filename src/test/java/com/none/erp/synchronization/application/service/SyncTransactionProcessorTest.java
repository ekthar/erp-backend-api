package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.synchronization.application.apply.SyncApplyResult;
import com.none.erp.synchronization.application.apply.SyncTransactionApplier;
import com.none.erp.synchronization.application.apply.SyncTransactionApplierRegistry;
import com.none.erp.synchronization.domain.SyncTransactionState;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository;
import com.none.erp.synchronization.domain.repository.SyncTransactionRepository.TransactionRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SyncTransactionProcessorTest {

    @Mock private SyncTransactionRepository transactionRepository;
    @Mock private SyncTransactionApplierRegistry registry;
    @Mock private SyncTransactionApplier applier;

    private SyncTransactionProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new SyncTransactionProcessor(transactionRepository, new ObjectMapper(), registry, 50);
    }

    @Test
    void applyOneDispatchesToRegisteredApplierAndSettlesApplied() {
        stubRow(row("INVENTORY_ADJUSTMENT", "sync-1"));
        when(registry.find("INVENTORY_ADJUSTMENT")).thenReturn(Optional.of(applier));
        when(applier.apply(anyLong(), anyString(), any()))
                .thenReturn(SyncApplyResult.applied(Map.of("movementId", 100)));

        processor.applyOne(1L);

        verify(applier).apply(eq(42L), eq("sync-1"), any());
        // Settlement writes the terminal state onto the transaction row.
        verify(transactionRepository).settle(eq(1L), eq(SyncTransactionState.APPLIED.name()), anyString(),
                isNull(), any(OffsetDateTime.class));
    }

    @Test
    void applyOneWithoutApplierFailsWithNoApplier() {
        stubRow(row("MYSTERY_TYPE", "sync-2"));
        when(registry.find("MYSTERY_TYPE")).thenReturn(Optional.empty());

        processor.applyOne(1L);

        verify(applier, never()).apply(anyLong(), anyString(), any());
        verify(transactionRepository).settle(eq(1L), eq(SyncTransactionState.FAILED.name()), isNull(),
                eq("NO_APPLIER"), any(OffsetDateTime.class));
    }

    @Test
    void applyOneIgnoresMissingRow() {
        stubRow(null);

        processor.applyOne(1L);

        verify(registry, never()).find(anyString());
        verify(transactionRepository, never()).settle(anyLong(), anyString(), any(), any(),
                any(OffsetDateTime.class));
    }

    @Test
    void applyOneReturnsRetryableFailureToPendingWithErrorCode() {
        stubRow(row("SALE", "sync-3"));
        when(registry.find("SALE")).thenReturn(Optional.of(applier));
        when(applier.apply(anyLong(), anyString(), any()))
                .thenReturn(SyncApplyResult.retryable("STOCK_MISSING"));

        processor.applyOne(1L);

        verify(transactionRepository).updateStateAndErrorCode(1L, SyncTransactionState.PENDING.name(), "STOCK_MISSING");
        verify(transactionRepository, never()).settle(anyLong(), anyString(), any(), any(),
                any(OffsetDateTime.class));
    }

    @Test
    void returnToPendingOnlyChangesState() {
        processor.returnToPending(1L);

        verify(transactionRepository).updateState(1L, SyncTransactionState.PENDING.name());
    }

    @Test
    void processBatchSettlesClaimedRowsAndReturnsFailedRowsToPending() {
        when(transactionRepository.claimDueTransactions(any(), anyString(), eq(50)))
                .thenReturn(java.util.List.of(1L, 2L));
        stubRowFor(1L, row("SALE", "sync-1"));
        stubRowFor(2L, row("SALE", "sync-2"));
        when(registry.find("SALE")).thenReturn(Optional.of(applier));
        when(applier.apply(anyLong(), anyString(), any()))
                .thenReturn(SyncApplyResult.applied(Map.of()))
                .thenThrow(new IllegalStateException("boom"));

        int settled = processor.processBatch(processor);

        assertThat(settled).isEqualTo(1);
        // The throwing row is returned to PENDING instead of being stuck in PROCESSING.
        verify(transactionRepository).updateState(2L, SyncTransactionState.PENDING.name());
    }

    private void stubRow(TransactionRow record) {
        when(transactionRepository.findById(1L)).thenReturn(Optional.ofNullable(record));
    }

    private void stubRowFor(Long id, TransactionRow record) {
        when(transactionRepository.findById(id)).thenReturn(Optional.ofNullable(record));
    }

    private TransactionRow row(String type, String idempotencyKey) {
        return new TransactionRow(1L, 42L, 9L, 1L, type, SyncTransactionState.PROCESSING.name(),
                idempotencyKey, null, "{}", null, null, null);
    }
}
