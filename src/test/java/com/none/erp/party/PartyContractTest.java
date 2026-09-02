package com.none.erp.party;

import com.none.erp.party.infrastructure.persistence.jooq.JooqPartyContract;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SQLDialect;
import org.jooq.impl.DSL;
import org.jooq.tools.jdbc.MockConnection;
import org.jooq.tools.jdbc.MockResult;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The party module is a pure contract plus its jOOQ implementation, so the coverage gap is closed
 * with a focused test of {@link JooqPartyContract} against a jOOQ mock connection: the supplier
 * check must be scoped to the requesting organization AND restricted to SUPPLIER parties, and must
 * report existence strictly from the database answer.
 */
class PartyContractTest {

    private static final List<Object> CAPTURED_BINDINGS = new CopyOnWriteArrayList<>();

    /** fetchExists wraps the lookup in {@code select exists (...)}, so the mock must answer a row. */
    private DSLContext dslAnswering(boolean exists) {
        Field<Boolean> existsField = DSL.field("exists", Boolean.class);
        Record record = DSL.using(SQLDialect.POSTGRES).newRecord(existsField);
        record.set(existsField, exists);
        return DSL.using(new MockConnection(context -> {
            CAPTURED_BINDINGS.clear();
            CAPTURED_BINDINGS.addAll(List.of(context.bindings()));
            return new MockResult[] { new MockResult(record) };
        }));
    }

    @Test
    void reportsSupplierWhenARowExistsInTheOrganization() {
        assertThat(new JooqPartyContract(dslAnswering(true)).isSupplierInOrganization(42L, 7L)).isTrue();
        assertThat(CAPTURED_BINDINGS).contains(7L, 42L, "SUPPLIER");
    }

    @Test
    void reportsNoSupplierWhenTheDatabaseSaysThereIsNone() {
        assertThat(new JooqPartyContract(dslAnswering(false)).isSupplierInOrganization(42L, 7L)).isFalse();
    }

    @Test
    void theOrganizationScopeIsPartOfTheSameLookup() {
        // Bindings are the supplier id, the organization id and the party type, so a supplier
        // belonging to a different organization can never satisfy the contract.
        new JooqPartyContract(dslAnswering(false)).isSupplierInOrganization(43L, 7L);

        assertThat(CAPTURED_BINDINGS).contains(7L, 43L, "SUPPLIER");
    }
}
