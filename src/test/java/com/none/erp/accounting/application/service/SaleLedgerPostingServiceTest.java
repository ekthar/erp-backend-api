package com.none.erp.accounting.application.service;

import com.none.erp.sale.event.SaleCompletedEvent;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectConditionStep;
import org.jooq.SelectJoinStep;
import org.jooq.SelectSelectStep;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_DEEP_STUBS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit coverage for the early-return guards of the accounting ledger posting: mapping lookup and the
 * idempotency guard. Full balanced-entry insertion is exercised end-to-end by the CI integration suite
 * against a real Postgres, since mocking the entire jOOQ insert fluent chain adds no behavioural value.
 */
class SaleLedgerPostingServiceTest {

    private static SaleCompletedEvent event() {
        return new SaleCompletedEvent(90L, "SL-1", 42L, 100L, 55L, LocalDate.of(2026, 8, 22), "INR",
                new BigDecimal("100.00"), BigDecimal.ZERO, new BigDecimal("18.00"), new BigDecimal("118.00"),
                List.of(), OffsetDateTime.now());
    }

    @Test
    @SuppressWarnings("unchecked")
    void noOpsWhenNoLedgerMappingExistsForOrganization() {
        DSLContext dsl = mock(DSLContext.class, RETURNS_DEEP_STUBS);
        SelectSelectStep<Record> select = mock(SelectSelectStep.class);
        SelectJoinStep<Record> from = mock(SelectJoinStep.class);
        SelectConditionStep<Record> where = mock(SelectConditionStep.class);
        when(dsl.select()).thenReturn(select);
        when(select.from(any(org.jooq.Table.class))).thenReturn(from);
        when(from.where(any(org.jooq.Condition.class))).thenReturn(where);
        when(where.fetchOne()).thenReturn(null);

        new SaleLedgerPostingService(dsl).post(event());

        // No mapping -> no journal entry is written.
        verify(dsl, never()).insertInto(any(org.jooq.Table.class));
    }

    @Test
    @SuppressWarnings("unchecked")
    void isIdempotentWhenSaleWasAlreadyPosted() {
        DSLContext dsl = mock(DSLContext.class, RETURNS_DEEP_STUBS);
        SelectSelectStep<Record> select = mock(SelectSelectStep.class);
        SelectJoinStep<Record> from = mock(SelectJoinStep.class);
        SelectConditionStep<Record> where = mock(SelectConditionStep.class);
        Record mapping = mock(Record.class);
        when(dsl.select()).thenReturn(select);
        when(select.from(any(org.jooq.Table.class))).thenReturn(from);
        when(from.where(any(org.jooq.Condition.class))).thenReturn(where);
        when(where.fetchOne()).thenReturn(mapping);
        // Existing journal entry for this SALE source -> idempotency guard trips.
        when(dsl.fetchExists(any(org.jooq.Select.class))).thenReturn(true);

        new SaleLedgerPostingService(dsl).post(event());

        verify(dsl, never()).insertInto(any(org.jooq.Table.class));
    }
}
