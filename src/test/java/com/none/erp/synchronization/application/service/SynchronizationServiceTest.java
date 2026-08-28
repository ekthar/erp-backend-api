package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.synchronization.application.dto.SynchronizationDto.RegisterDeviceRequest;
import com.none.erp.synchronization.application.dto.SynchronizationDto.ResolveConflictRequest;
import com.none.erp.synchronization.application.dto.SynchronizationDto.UploadTransactionRequest;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.InsertResultStep;
import org.jooq.InsertReturningStep;
import org.jooq.InsertSetMoreStep;
import org.jooq.InsertSetStep;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.Select;
import org.jooq.SelectConditionStep;
import org.jooq.SelectJoinStep;
import org.jooq.SelectSelectStep;
import org.jooq.Table;
import org.jooq.TableLike;
import org.jooq.UpdateConditionStep;
import org.jooq.UpdateResultStep;
import org.jooq.UpdateReturningStep;
import org.jooq.UpdateSetFirstStep;
import org.jooq.UpdateSetMoreStep;
import org.jooq.UpdateWhereStep;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * SynchronizationService drives jOOQ's DSLContext directly and uses a real ObjectMapper (a @Spy
 * equivalent, constructed here as a concrete instance) so JSON serialization runs for real. The
 * select/insert/update fluent chains are wired through builder mocks whose primary type is the entry
 * interface returned by select()/insertInto()/update(); RETURNS_SELF plus a few explicit self-return
 * stubs make each step return the same builder, which avoids the ambiguous overloaded set(Field,value)
 * signatures. Terminal fetchOne()/fetchExists()/execute() are stubbed per test.
 *
 * These tests assert the requiredOrganizationId()/MissingOrganizationContextException guard, the
 * ensureDevice active-device guard, the upload idempotency replay (existing idempotency key returns
 * without a new insert), the sequence-conflict state transition (differing request hash marks CONFLICT,
 * writes a sync_conflicts row and returns SEQUENCE_PAYLOAD_MISMATCH), the happy-path PENDING insert,
 * the registerDevice insert-vs-update branch and its null-row failure, and the status/resolve not-found
 * paths plus resolve happy path.
 */
@ExtendWith(MockitoExtension.class)
class SynchronizationServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;
    private static final Long DEVICE_ID = 9L;

    private DSLContext dsl;
    private ObjectMapper objectMapper;
    private SynchronizationService service;

    private SelectSelectStep<Record> selectBuilder;
    private InsertSetStep<Record> insertBuilder;
    private UpdateSetFirstStep<Record> updateBuilder;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        dsl = mock(DSLContext.class);
        objectMapper = new ObjectMapper();
        service = new SynchronizationService(dsl, objectMapper);

        // SELECT chain: select().from().where().and()...fetchOne()/fetch(). One builder covers the
        // whole read chain; only fetchOne()/fetch() terminals (which return non-self types) are stubbed.
        selectBuilder = mock(SelectSelectStep.class, withReturnsSelf(
                SelectJoinStep.class, SelectConditionStep.class,
                org.jooq.SelectConnectByStep.class, org.jooq.SelectOrderByStep.class,
                org.jooq.SelectLimitStep.class, org.jooq.SelectForUpdateStep.class,
                org.jooq.ResultQuery.class));
        lenient().doReturn(selectBuilder).when(dsl).select();
        lenient().doReturn(selectBuilder).when(selectBuilder).from(any(TableLike.class));
        lenient().doReturn(selectBuilder).when((org.jooq.SelectWhereStep<Record>) selectBuilder)
                .where(any(Condition.class));
        lenient().doReturn(selectBuilder).when((SelectConditionStep<Record>) selectBuilder)
                .and(any(Condition.class));

        // INSERT chain.
        insertBuilder = mock(InsertSetStep.class, withReturnsSelf(
                InsertSetMoreStep.class, InsertReturningStep.class, InsertResultStep.class));
        lenient().doReturn(insertBuilder).when(dsl).insertInto(any(Table.class));
        lenient().doReturn(insertBuilder).when(insertBuilder).set(any(Field.class), nullable(Object.class));
        lenient().doReturn(insertBuilder).when((InsertReturningStep<Record>) insertBuilder).returning();

        // UPDATE chain.
        updateBuilder = mock(UpdateSetFirstStep.class, withReturnsSelf(
                UpdateSetMoreStep.class, UpdateConditionStep.class,
                UpdateReturningStep.class, UpdateResultStep.class));
        lenient().doReturn(updateBuilder).when(dsl).update(any(Table.class));
        lenient().doReturn(updateBuilder).when((UpdateSetMoreStep<Record>) updateBuilder)
                .set(any(Field.class), nullable(Object.class));
        lenient().doReturn(updateBuilder).when((UpdateWhereStep<Record>) updateBuilder)
                .where(any(Condition.class));
        lenient().doReturn(updateBuilder).when((UpdateConditionStep<Record>) updateBuilder)
                .and(any(Condition.class));
        lenient().doReturn(updateBuilder).when((UpdateReturningStep<Record>) updateBuilder).returning();
        lenient().when(((UpdateResultStep<Record>) updateBuilder).execute()).thenReturn(1);
    }

    private static org.mockito.MockSettings withReturnsSelf(Class<?>... extras) {
        return org.mockito.Mockito.withSettings().defaultAnswer(RETURNS_SELF).extraInterfaces(extras);
    }

    @SuppressWarnings("unchecked")
    private Record selectFetchOne() {
        return ((org.jooq.ResultQuery<Record>) selectBuilder).fetchOne();
    }

    @SuppressWarnings("unchecked")
    private InsertResultStep<Record> insertResult() {
        return (InsertResultStep<Record>) insertBuilder;
    }

    @SuppressWarnings("unchecked")
    private UpdateResultStep<Record> updateResult() {
        return (UpdateResultStep<Record>) updateBuilder;
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    // ---- requiredOrganizationId guard ----

    @Test
    void registerDeviceThrowsWhenNoOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0")))
                .isInstanceOf(MissingOrganizationContextException.class);
    }

    // ---- registerDevice ----

    @Test
    void registerDeviceInsertsWhenDeviceIsNew() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Record inserted = deviceRow();
        when(selectFetchOne()).thenReturn(null); // no existing device -> insert path
        when(insertResult().fetchOne()).thenReturn(inserted);

        var response = service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0"));

        assertThat(response.id()).isEqualTo(100L);
        verify(insertResult()).fetchOne();
    }

    @Test
    void registerDeviceUpdatesWhenDeviceAlreadyExists() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Record existing = mock(Record.class);
        lenient().when(existing.get("id", Long.class)).thenReturn(55L);
        Record updated = deviceRow();
        when(selectFetchOne()).thenReturn(existing); // existing device -> update path
        when(updateResult().fetchOne()).thenReturn(updated);

        service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0"));

        verify(updateResult()).fetchOne();
        verify(insertResult(), never()).fetchOne();
    }

    @Test
    void registerDeviceThrowsWhenPersistedRowIsNull() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(selectFetchOne()).thenReturn(null);
        when(insertResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Device registration failed");
    }

    // ---- ensureDevice guard (drives upload/checkpoint/download) ----

    @Test
    void uploadThrowsWhenDeviceNotActive() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(false);

        assertThatThrownBy(() -> service.upload(uploadRequest()))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Device is not active in the organization");
    }

    // ---- upload idempotency ----

    @Test
    void uploadReturnsExistingResultForKnownIdempotencyKeyWithoutInserting() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        Record existing = mock(Record.class);
        lenient().when(existing.get("id", Long.class)).thenReturn(500L);
        lenient().when(existing.get("state", String.class)).thenReturn("PROCESSED");
        when(selectFetchOne()).thenReturn(existing); // first select (idempotency key) returns a row

        var response = service.upload(uploadRequest());

        assertThat(response.transactionId()).isEqualTo(500L);
        assertThat(response.state()).isEqualTo("PROCESSED");
        verify(dsl, never()).insertInto(any(Table.class));
    }

    // ---- upload sequence conflict ----

    @Test
    void uploadMarksConflictWhenSameSequenceHasDifferentHash() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        Record sequenceRow = mock(Record.class);
        lenient().when(sequenceRow.get("id", Long.class)).thenReturn(777L);
        lenient().when(sequenceRow.get("request_hash", String.class)).thenReturn("DIFFERENT-HASH");
        lenient().when(sequenceRow.get("payload_json", JSONB.class)).thenReturn(JSONB.valueOf("{}"));
        // First select (idempotency) returns null, second select (sequence) returns the conflicting row.
        when(selectFetchOne()).thenReturn(null).thenReturn(sequenceRow);

        var response = service.upload(uploadRequest());

        assertThat(response.state()).isEqualTo("CONFLICT");
        assertThat(response.errorCode()).isEqualTo("SEQUENCE_PAYLOAD_MISMATCH");
        assertThat(response.transactionId()).isEqualTo(777L);
        // A sync_conflicts row is inserted and the transaction is flipped to CONFLICT.
        verify(dsl).insertInto(any(Table.class));
        verify(updateResult()).execute();
    }

    @Test
    void uploadReturnsExistingWhenSameSequenceHasMatchingHash() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        String matchingHash = sha256(objectMapper_writeValueAsString(Map.of("k", "v")));
        Record sequenceRow = mock(Record.class);
        lenient().when(sequenceRow.get("id", Long.class)).thenReturn(778L);
        lenient().when(sequenceRow.get("request_hash", String.class)).thenReturn(matchingHash);
        lenient().when(sequenceRow.get("state", String.class)).thenReturn("PENDING");
        when(selectFetchOne()).thenReturn(null).thenReturn(sequenceRow);

        var response = service.upload(uploadRequestWithPayload(Map.of("k", "v")));

        assertThat(response.transactionId()).isEqualTo(778L);
        assertThat(response.state()).isEqualTo("PENDING");
        // No new insert and no conflict update on an idempotent replay of the same sequence.
        verify(dsl, never()).insertInto(any(Table.class));
        verify(updateResult(), never()).execute();
    }

    // ---- upload happy path ----

    @Test
    void uploadInsertsPendingTransactionOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        when(selectFetchOne()).thenReturn(null).thenReturn(null); // no idempotency, no sequence row
        Record inserted = mock(Record.class);
        lenient().when(inserted.get("id", Long.class)).thenReturn(900L);
        lenient().when(inserted.get("state", String.class)).thenReturn("PENDING");
        when(insertResult().fetchOne()).thenReturn(inserted);

        var response = service.upload(uploadRequest());

        assertThat(response.transactionId()).isEqualTo(900L);
        assertThat(response.state()).isEqualTo("PENDING");
    }

    @Test
    void uploadThrowsWhenInsertReturnsNullRow() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        when(selectFetchOne()).thenReturn(null).thenReturn(null);
        when(insertResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.upload(uploadRequest()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("was not queued");
    }

    // ---- status ----

    @Test
    void statusThrowsWhenTransactionNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(selectFetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.status(1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("was not found");
    }

    @Test
    void statusRequiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.status(1L))
                .isInstanceOf(MissingOrganizationContextException.class);
    }

    // ---- resolve ----

    @Test
    void resolveThrowsWhenConflictNotFound() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(updateResult().fetchOne()).thenReturn(null);

        assertThatThrownBy(() -> service.resolve(1L, new ResolveConflictRequest("accepted", Map.of())))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("was not found");
    }

    @Test
    void resolveReturnsConflictOnHappyPath() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Record row = mock(Record.class);
        lenient().when(row.get("id", Long.class)).thenReturn(321L);
        when(updateResult().fetchOne()).thenReturn(row);

        var response = service.resolve(1L, new ResolveConflictRequest("accepted", Map.of("note", "ok")));

        assertThat(response.id()).isEqualTo(321L);
    }

    // ---- helpers ----

    private UploadTransactionRequest uploadRequest() {
        return uploadRequestWithPayload(Map.of("amount", 10));
    }

    private UploadTransactionRequest uploadRequestWithPayload(Map<String, Object> payload) {
        return new UploadTransactionRequest(DEVICE_ID, 1L, "idem-1", "SALE", payload);
    }

    private Record deviceRow() {
        Record row = mock(Record.class);
        lenient().when(row.get("id", Long.class)).thenReturn(100L);
        return row;
    }

    private String objectMapper_writeValueAsString(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(String value) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(md.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
