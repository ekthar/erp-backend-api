package com.none.erp.weighing.infrastructure.persistence.jooq;

import com.none.erp.weighing.domain.repository.WeighingRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqWeighingRepository implements WeighingRepository {

    private final DSLContext dsl;

    public JooqWeighingRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean insertImportRow(Long organizationId, Long createdBy, OffsetDateTime updatedAt, ImportRow row) {
        Long id = dsl.insertInto(table("weighing_records"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("ticket_number", String.class), row.ticketNumber())
                .set(field("device_identifier", String.class), (String) null)
                .set(field("vehicle_number", String.class), row.vehicleNumber())
                .set(field("material", String.class), row.material())
                .set(field("gross_weight", BigDecimal.class), row.grossWeight())
                .set(field("tare_weight", BigDecimal.class), row.tareWeight())
                .set(field("net_weight", BigDecimal.class), row.netWeight())
                .set(field("unit", String.class), row.unit())
                .set(field("weighed_at", OffsetDateTime.class), row.weighedAt())
                .set(field("imported_by", Long.class), createdBy)
                .set(field("created_by", Long.class), createdBy)
                .set(field("updated_at", OffsetDateTime.class), updatedAt)
                .onConflictDoNothing()
                .returningResult(field("id", Long.class))
                .fetchOne(field("id", Long.class));
        return id != null;
    }

    @Override
    public List<WeighingRow> findByOrganizationId(Long organizationId, int limit, int offset) {
        return dsl.select()
                .from(table("weighing_records"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("weighed_at").desc(), field("id").desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::toRow);
    }

    @Override
    public long countByOrganizationId(Long organizationId) {
        Long total = dsl.selectCount()
                .from(table("weighing_records"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchOne(0, long.class);
        return total == null ? 0L : total;
    }

    @Override
    public Optional<WeighingRow> findByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.select()
                .from(table("weighing_records"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(this::toRow);
    }

    private WeighingRow toRow(Record record) {
        return new WeighingRow(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("ticket_number", String.class),
                record.get("device_identifier", String.class),
                record.get("vehicle_number", String.class),
                record.get("material", String.class),
                record.get("gross_weight", BigDecimal.class),
                record.get("tare_weight", BigDecimal.class),
                record.get("net_weight", BigDecimal.class),
                record.get("unit", String.class),
                record.get("weighed_at", OffsetDateTime.class),
                record.get("imported_by", Long.class),
                record.get("created_at", OffsetDateTime.class));
    }
}
