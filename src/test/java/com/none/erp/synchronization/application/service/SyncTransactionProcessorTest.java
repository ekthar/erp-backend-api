package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.synchronization.application.apply.SyncApplyResult;
import com.none.erp.synchronization.application.apply.SyncTransactionApplier;
import com.none.erp.synchronization.application.apply.SyncTransactionApplierRegistry;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.Table;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SyncTransactionProcessorTest {

    private final DSLContext dsl = mock(DSLContext.class, RETURNS_DEEP_STUBS);
    @Mock private SyncTransactionApplierRegistry registry;
    @Mock private SyncTransactionApplier applier;

    private SyncTransactionProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new SyncTransactionProcessor(dsl, new ObjectMapper(), registry, 50);
    }

    @Test
    void applyOneDispatchesToRegisteredApplierAndSettlesApplied() {
        stubRow(row("INVENTORY_ADJUSTMENT", "sync-1"));
        when(registry.find("INVENTORY_ADJUSTMENT")).thenReturn(Optional.of(applier));
        when(applier.apply(anyLong(), anyString(), any()))
                .thenReturn(SyncApplyResult.applied(Map.of("movementId", 100)));

        processor.applyOne(1L);

        verify(applier).apply(eqLong(42L), eqString("sync-1"), any());
        // Settlement writes an update to the transaction row.
        verify(dsl).update(any(Table.class));
    }

    @Test
    void applyOneWithoutApplierFailsWithNoApplier() {
        stubRow(row("MYSTERY_TYPE", "sync-2"));
        when(registry.find("MYSTERY_TYPE")).thenReturn(Optional.empty());

        processor.applyOne(1L);

        verify(applier, org.mockito.Mockito.never()).apply(anyLong(), anyString(), any());
        verify(dsl).update(any(Table.class));
    }

    @Test
    void applyOneIgnoresMissingRow() {
        stubRow(null);

        processor.applyOne(1L);

        verify(registry, org.mockito.Mockito.never()).find(anyString());
    }

    private void stubRow(Record record) {
        // The processor reads the row via dsl.select().from(...).where(...).fetchOne(); the deep-stub
        // returns a chain of mocks, so we only need to pin the terminal fetchOne().
        when(dsl.select().from(any(Table.class)).where(any(org.jooq.Condition.class)).fetchOne())
                .thenReturn(record);
    }

    private Record row(String type, String idempotencyKey) {
        Record record = mock(Record.class);
        when(record.get("organization_id", Long.class)).thenReturn(42L);
        when(record.get("transaction_type", String.class)).thenReturn(type);
        when(record.get("idempotency_key", String.class)).thenReturn(idempotencyKey);
        when(record.get("payload_json", JSONB.class)).thenReturn(JSONB.valueOf("{}"));
        return record;
    }

    private static Long eqLong(long value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }

    private static String eqString(String value) {
        return org.mockito.ArgumentMatchers.eq(value);
    }
}
