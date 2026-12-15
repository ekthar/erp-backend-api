package com.none.erp.pdc.infrastructure.persistence.jooq;

import com.none.erp.pdc.domain.model.PdcDayLimit;
import com.none.erp.pdc.domain.repository.PdcDayLimitRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPdcDayLimitRepository implements PdcDayLimitRepository {

    private static final Table<Record> DAY_LIMITS = table("pdc_day_limits");

    private final DSLContext dsl;

    public JooqPdcDayLimitRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<PdcDayLimit> find(Long organizationId, LocalDate limitDate) {
        return dsl.select()
                .from(DAY_LIMITS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("limit_date", LocalDate.class).eq(limitDate))
                .fetchOptional(JooqPdcDayLimitRepository::map);
    }

    @Override
    public PdcDayLimit upsert(Long organizationId, LocalDate limitDate, BigDecimal maxTotal, Long userId) {
        OffsetDateTime now = OffsetDateTime.now();
        Record record = dsl.insertInto(DAY_LIMITS)
                .set(field("organization_id", Long.class), organizationId)
                .set(field("limit_date", LocalDate.class), limitDate)
                .set(field("max_total", BigDecimal.class), maxTotal)
                .set(field("created_by", Long.class), userId)
                .set(field("updated_by", Long.class), userId)
                .set(field("created_at", OffsetDateTime.class), now)
                .set(field("updated_at", OffsetDateTime.class), now)
                .onConflict(field("organization_id"), field("limit_date"))
                .doUpdate()
                .set(field("max_total", BigDecimal.class), maxTotal)
                .set(field("updated_by", Long.class), userId)
                .set(field("updated_at", OffsetDateTime.class), now)
                // DAY_LIMITS is an untyped table: a no-arg .returning() resolves to an
                // EMPTY projection (jOOQ cannot infer the columns), so the RETURNING
                // clause is dropped and fetchOne() sees no row. List columns explicitly.
                .returningResult(field("id", Long.class),
                        field("organization_id", Long.class), field("limit_date", LocalDate.class),
                        field("max_total", BigDecimal.class), field("created_by", Long.class),
                        field("updated_by", Long.class), field("created_at", OffsetDateTime.class),
                        field("updated_at", OffsetDateTime.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("PDC day limit upsert returned no row");
        }
        return map(record);
    }

    @Override
    public List<PdcDayLimit> findBetween(Long organizationId, LocalDate from, LocalDate to) {
        return dsl.select()
                .from(DAY_LIMITS)
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(from == null
                        ? org.jooq.impl.DSL.trueCondition()
                        : field("limit_date", LocalDate.class).ge(from))
                .and(to == null
                        ? org.jooq.impl.DSL.trueCondition()
                        : field("limit_date", LocalDate.class).le(to))
                .orderBy(field("limit_date", LocalDate.class).asc())
                .fetch(JooqPdcDayLimitRepository::map);
    }

    private static PdcDayLimit map(Record record) {
        return new PdcDayLimit(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("limit_date", LocalDate.class),
                record.get("max_total", BigDecimal.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class));
    }
}
