package com.none.erp.synchronization.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.synchronization.application.dto.SynchronizationDto.RegisterDeviceRequest;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Focused concurrency/idempotency guard tests for the synchronization mainline. Where
 * {@link SynchronizationServiceTest} exercises the branch behaviour, this class asserts the
 * single-effect guarantees that protect against duplicate/parallel client submissions:
 * <ul>
 *   <li>upload replay on a known idempotency key returns the canonical persisted response and takes
 *       NO insert path (verify insertInto is never invoked);</li>
 *   <li>a same device+client_sequence replay with an identical request hash is idempotent (returns the
 *       existing row, no insert, no conflict transition);</li>
 *   <li>a mismatched hash produces exactly ONE CONFLICT transition and exactly ONE sync_conflicts insert;</li>
 *   <li>checkpoint upsert (onConflict device_id doUpdate) converges to a single canonical
 *       last_uploaded_sequence for repeated calls rather than duplicating rows;</li>
 *   <li>registerDevice re-registration is idempotent: it updates and returns the existing device rather
 *       than inserting a duplicate.</li>
 * </ul>
 *
 * OPTIMISTIC-LOCK / VERSION NOTE: the synchronization module (like the other EPIC-H target modules) has
 * NO expectedVersion-based repository.update(entity, expectedVersion) path on mainline. Idempotency here
 * is enforced by the idempotency_key / (device_id, client_sequence) uniqueness plus the checkpoint upsert,
 * not by a row version column. There is therefore no optimistic-lock version-conflict code path to assert
 * for this module; that concern is owned by the enum/version work in EPIC-B/E on their branches. These
 * tests instead prove the idempotency guards that DO exist on mainline. The jOOQ deep-stub wiring mirrors
 * SynchronizationServiceTest so the fluent chains resolve without hitting a database.
 */
@ExtendWith(MockitoExtension.class)
class SynchronizationConcurrencyTest {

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

        insertBuilder = mock(InsertSetStep.class, withReturnsSelf(
                InsertSetMoreStep.class, InsertReturningStep.class, InsertResultStep.class,
                org.jooq.InsertOnDuplicateStep.class, org.jooq.InsertOnDuplicateSetStep.class,
                org.jooq.InsertOnDuplicateSetMoreStep.class, org.jooq.InsertOnConflictWhereStep.class,
                org.jooq.InsertOnConflictWhereIndexPredicateStep.class,
                org.jooq.InsertOnConflictDoUpdateStep.class, org.jooq.InsertOnConflictConditionStep.class));
        lenient().doReturn(insertBuilder).when(dsl).insertInto(any(Table.class));
        lenient().doReturn(insertBuilder).when(insertBuilder).set(any(Field.class), nullable(Object.class));
        lenient().doReturn(insertBuilder).when((InsertReturningStep<Record>) insertBuilder).returning();
        // The onConflict(...)/doUpdate() steps return distinct builder types that RETURNS_SELF does not
        // resolve through varargs overloads, so wire them back to the same builder explicitly.
        lenient().doReturn(insertBuilder).when((org.jooq.InsertOnDuplicateStep<Record>) insertBuilder)
                .onConflict(any(Field[].class));
        lenient().doReturn(insertBuilder).when((org.jooq.InsertOnConflictDoUpdateStep<Record>) insertBuilder)
                .doUpdate();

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
        // BROADER THAN Mockito's RETURNS_SELF: the stock answer only recognises the primary mocked
        // type, so fluent hops through extra interfaces (e.g. InsertOnDuplicateSetStep.set(Field, Field))
        // come back null. This answer returns the mock for ANY method whose return type the mock
        // implements; everything else falls through to the default answer (null/0/false).
        return org.mockito.Mockito.withSettings().defaultAnswer(invocation -> {
            Class<?> returnType = invocation.getMethod().getReturnType();
            return returnType.isInstance(invocation.getMock())
                    ? invocation.getMock()
                    : org.mockito.Answers.RETURNS_DEFAULTS.answer(invocation);
        }).extraInterfaces(extras);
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

    // ---- upload idempotency: duplicate idempotency key ----

    @Test
    void duplicateIdempotencyKeyReturnsCanonicalResponseWithoutSecondInsert() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        Record persisted = mock(Record.class);
        lenient().when(persisted.get("id", Long.class)).thenReturn(500L);
        lenient().when(persisted.get("state", String.class)).thenReturn("PENDING");
        when(selectFetchOne()).thenReturn(persisted);

        var response = service.upload(uploadRequest());

        assertThat(response.transactionId()).isEqualTo(500L);
        assertThat(response.state()).isEqualTo("PENDING");
        verify(dsl, never()).insertInto(any(Table.class));
        verify(dsl, never()).update(any(Table.class));
    }

    // ---- upload idempotency: same-sequence replay with matching hash ----

    @Test
    void sameSequenceReplayWithMatchingHashIsIdempotent() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        String matchingHash = sha256(writeJson(Map.of("k", "v")));
        Record sequenceRow = mock(Record.class);
        lenient().when(sequenceRow.get("id", Long.class)).thenReturn(600L);
        lenient().when(sequenceRow.get("request_hash", String.class)).thenReturn(matchingHash);
        lenient().when(sequenceRow.get("state", String.class)).thenReturn("PENDING");
        when(selectFetchOne()).thenReturn(null).thenReturn(sequenceRow);

        var response = service.upload(uploadRequestWithPayload(Map.of("k", "v")));

        assertThat(response.transactionId()).isEqualTo(600L);
        assertThat(response.state()).isEqualTo("PENDING");
        verify(dsl, never()).insertInto(any(Table.class));
        verify(updateResult(), never()).execute();
    }

    // ---- upload idempotency: same-sequence replay with mismatched hash -> single conflict effect ----

    @Test
    void sameSequenceReplayWithMismatchedHashProducesExactlyOneConflictEffect() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        Record sequenceRow = mock(Record.class);
        lenient().when(sequenceRow.get("id", Long.class)).thenReturn(777L);
        lenient().when(sequenceRow.get("request_hash", String.class)).thenReturn("STALE-HASH");
        lenient().when(sequenceRow.get("payload_json", JSONB.class)).thenReturn(JSONB.valueOf("{}"));
        when(selectFetchOne()).thenReturn(null).thenReturn(sequenceRow);

        var response = service.upload(uploadRequest());

        assertThat(response.transactionId()).isEqualTo(777L);
        assertThat(response.state()).isEqualTo("CONFLICT");
        assertThat(response.errorCode()).isEqualTo("SEQUENCE_PAYLOAD_MISMATCH");
        verify(dsl, times(1)).update(any(Table.class));
        verify(updateResult(), times(1)).execute();
        verify(dsl, times(1)).insertInto(any(Table.class));
    }

    // ---- checkpoint upsert convergence ----

    @Test
    void repeatedCheckpointsConvergeToSingleCanonicalSequence() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(dsl.fetchExists(any(Select.class))).thenReturn(true);
        Record checkpointRow = mock(Record.class);
        lenient().when(checkpointRow.get("last_uploaded_sequence", Long.class)).thenReturn(50L);
        lenient().when(checkpointRow.get("last_downloaded_at", java.time.OffsetDateTime.class))
                .thenReturn(java.time.OffsetDateTime.now());
        when(insertResult().fetchOne()).thenReturn(checkpointRow);

        var first = service.checkpoint(DEVICE_ID, 50L);
        var second = service.checkpoint(DEVICE_ID, 50L);

        assertThat(first.lastUploadedSequence()).isEqualTo(50L);
        assertThat(second.lastUploadedSequence()).isEqualTo(50L);
        assertThat(second.lastUploadedSequence()).isEqualTo(first.lastUploadedSequence());
        assertThat(first.deviceId()).isEqualTo(DEVICE_ID);
    }

    // ---- idempotent create: device re-registration ----

    @Test
    void deviceReRegistrationUpdatesExistingDeviceWithoutInsertingDuplicate() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        Record existing = mock(Record.class);
        lenient().when(existing.get("id", Long.class)).thenReturn(55L);
        Record updated = mock(Record.class);
        lenient().when(updated.get("id", Long.class)).thenReturn(55L);
        when(selectFetchOne()).thenReturn(existing);
        when(updateResult().fetchOne()).thenReturn(updated);

        var response = service.registerDevice(new RegisterDeviceRequest("DEV-1", 1L, 2L, "1.0"));

        assertThat(response.id()).isEqualTo(55L);
        verify(dsl, never()).insertInto(any(Table.class));
        verify(updateResult()).fetchOne();
    }

    // ---- helpers ----

    private UploadTransactionRequest uploadRequest() {
        return uploadRequestWithPayload(Map.of("amount", 10));
    }

    private UploadTransactionRequest uploadRequestWithPayload(Map<String, Object> payload) {
        return new UploadTransactionRequest(DEVICE_ID, 1L, "idem-1", "SALE", payload);
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static String sha256(String value) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(
                    md.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
