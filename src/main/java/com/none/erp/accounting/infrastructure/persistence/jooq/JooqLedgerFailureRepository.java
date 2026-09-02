package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.repository.LedgerFailureRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqLedgerFailureRepository implements LedgerFailureRepository {

    private static final Logger log = LoggerFactory.getLogger(JooqLedgerFailureRepository.class);

    private final DSLContext dsl;

    public JooqLedgerFailureRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void record(Long organizationId, String aggregateType, Long aggregateId,
                       String eventType, String errorMessage) {
        try {
            dsl.insertInto(table("ledger_failures"))
                    .set(field("organization_id", Long.class), organizationId)
                    .set(field("aggregate_type", String.class), aggregateType)
                    .set(field("aggregate_id", Long.class), aggregateId)
                    .set(field("event_type", String.class), eventType)
                    .set(field("error_message", String.class), truncate(errorMessage))
                    .set(field("occurred_at", OffsetDateTime.class), OffsetDateTime.now())
                    .execute();
        } catch (RuntimeException exception) {
            // Recording the marker is best-effort: the original posting failure has already
            // been logged with ERROR by the listener, and a marker write failure must not
            // surface a new error for an already-committed source document.
            log.error("Failed to record ledger failure marker for {} {} (organization {})",
                    aggregateType, aggregateId, organizationId, exception);
        }
    }

    private String truncate(String value) {
        if (value == null) {
            return null;
        }
        return value.length() <= 1000 ? value : value.substring(0, 1000);
    }
}
