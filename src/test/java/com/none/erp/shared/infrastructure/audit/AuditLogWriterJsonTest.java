package com.none.erp.shared.infrastructure.audit;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jooq.DSLContext;
import org.jooq.JSON;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Regression test for PR issues #75/#76: a non-JSON audit payload (e.g. the literal string
 * "Promotion" from a {@code toString()} snapshot) used to reach the JSONB insert and made
 * PostgreSQL reject the statement, taking the business transaction down with it. The writer
 * is the single choke point, so it must guarantee valid JSON for every payload shape:
 * objects, plain strings, nulls, dates-as-text and collections.
 */
class AuditLogWriterJsonTest {

    private static final List<Object> CAPTURED_BINDINGS = new CopyOnWriteArrayList<>();
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private DSLContext dslCapturingInsert() {
        return DSL.using(new MockConnection(context -> {
            CAPTURED_BINDINGS.clear();
            CAPTURED_BINDINGS.addAll(java.util.Arrays.asList(context.bindings()));
            return new MockResult[] { new MockResult(1, null) };
        }));
    }

    @Test
    void storesValidJsonPayloadVerbatim() {
        String payload = "{\"id\":1,\"code\":\"PROMO1\"}";
        new AuditLogWriter(dslCapturingInsert(), MAPPER).write(42L, 7L, "PROMOTION", 1L, "CREATE", null, payload);

        JSON bound = boundJson();
        assertThat(bound.data()).isEqualTo(payload);
    }

    @Test
    void storesNonJsonStringPayloadAsAJsonString() {
        new AuditLogWriter(dslCapturingInsert(), MAPPER).write(42L, 7L, "PROMOTION", 1L, "CREATE", null, "Promotion");

        JSON bound = boundJson();
        JsonNode parsed = assertParses(bound.data());
        assertThat(parsed.isTextual()).isTrue();
        assertThat(parsed.textValue()).isEqualTo("Promotion");
    }

    @Test
    void aFailingAuditInsertNeverPropagatesToTheBusinessAction() {
        // The writer shares the caller's transaction, so a rejected insert (e.g. a DB
        // constraint) must not roll back the business action it observes.
        DSLContext failingDsl = DSL.using(new MockConnection(context -> {
            throw new RuntimeException("simulated database failure");
        }));
        new AuditLogWriter(failingDsl, MAPPER).write(42L, 7L, "PROMOTION", 1L, "CREATE", null, "{\"ok\":true}");
    }

    @Test
    void handlesNullBeforeAndAfterPayloads() {
        new AuditLogWriter(dslCapturingInsert(), MAPPER).write(42L, 7L, "PROMOTION", 1L, "CREATE", null, null);

        assertThat(CAPTURED_BINDINGS.get(5)).isNull();
        assertThat(CAPTURED_BINDINGS.get(6)).isNull();
    }

    @Test
    void keepsPayloadShapesThatAreValidJsonEvenIfUnusual() {
        // Numbers, booleans and bare dates are valid JSON documents; the writer must not
        // second-guess callers whose payload already parses.
        for (String payload : new String[] {"123", "true", "\"2026-09-01\"", "[1,2,3]"}) {
            new AuditLogWriter(dslCapturingInsert(), MAPPER).write(42L, 7L, "PROMOTION", 1L, "CREATE", null, payload);
            JSON bound = boundJson();
            assertThat(bound.data()).isEqualTo(payload);
            assertThat(assertParses(bound.data()).isNull()).isFalse();
        }
    }

    /** The mock connection stores JSON binds through their textual conversion. */
    private JSON boundJson() {
        Object bound = CAPTURED_BINDINGS.get(6);
        return bound == null ? null : JSON.json(bound.toString());
    }

    private JsonNode assertParses(String json) {
        try {
            return MAPPER.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException("Audit payload stored in a JSON column is not valid JSON: " + json, e);
        }
    }
}
