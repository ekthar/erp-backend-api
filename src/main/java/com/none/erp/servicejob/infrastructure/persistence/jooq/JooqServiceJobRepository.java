package com.none.erp.servicejob.infrastructure.persistence.jooq;

import com.none.erp.servicejob.domain.repository.ServiceJobRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqServiceJobRepository implements ServiceJobRepository {

    private final DSLContext dsl;

    public JooqServiceJobRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Long insert(Long organizationId, Long customerId, String jobNo, String description,
                       OffsetDateTime openedAt, OffsetDateTime receivedAt) {
        return dsl.insertInto(table("service_jobs"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("customer_id", Long.class), customerId)
                .set(field("job_no", String.class), jobNo)
                .set(field("description", String.class), description)
                .set(field("complaint", String.class), description)
                .set(field("opened_at", OffsetDateTime.class), openedAt)
                .set(field("received_at", OffsetDateTime.class), receivedAt)
                .returning(field("id", Long.class))
                .fetchOne(field("id", Long.class));
    }

    @Override
    public Long nextJobNumber() {
        Long value = dsl.select(field("nextval('service_job_number_seq')", Long.class))
                .fetchOne(0, Long.class);
        if (value == null) {
            throw new IllegalStateException("service_job_number_seq returned no value");
        }
        return value;
    }

    @Override
    public Optional<ServiceJobRow> updateStatus(Long id, Long organizationId, String status,
                                                OffsetDateTime closedAt, OffsetDateTime updatedAt) {
        Record row = dsl.update(table("service_jobs"))
                .set(field("status", String.class), status)
                .set(field("closed_at"), closedAt)
                .set(field("updated_at"), updatedAt)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                // returning() on a plain table renders no RETURNING clause (empty
                // table.fields()); return the id and reload the row.
                .returning(field("id", Long.class))
                .fetchOne();
        return row == null ? Optional.empty() : findByIdAndOrganizationId(id, organizationId);
    }

    @Override
    public Optional<ServiceJobRow> findByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.select()
                .from(table("service_jobs"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(this::toRow);
    }

    private ServiceJobRow toRow(Record record) {
        return new ServiceJobRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("job_no", String.class),
                record.get("customer_id", Long.class),
                record.get("status", String.class),
                record.get("description", String.class),
                record.get("opened_at", OffsetDateTime.class),
                record.get("closed_at", OffsetDateTime.class));
    }
}
