package com.none.erp.report.repository;

import com.none.erp.report.domain.ReportDefinition;
import com.none.erp.report.domain.ReportVisibility;
import com.none.erp.report.domain.SavedReportDefinition;
import com.none.erp.report.domain.exception.ReportExceptions;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ implementation of {@link ReportDefinitionRepository}. Writes and reads ONLY
 * the engine-owned {@code report_definitions} table (no cross-module or reporting_*
 * access), mirroring the promotion repository's style: {@code DSLContext}, JSONB
 * binding, {@code version}-based optimistic locking and audit columns populated
 * from {@link CurrentUserContext}.
 *
 * <p>Scoping model:
 * <ul>
 *   <li>Org isolation is always applied for a regular user; a super administrator
 *       (null effective org) reads across tenants.</li>
 *   <li>Within a tenant, a caller sees {@code ORG_SHARED} definitions plus their own
 *       {@code PRIVATE} definitions (created_by = current user). Archived
 *       definitions are excluded from listings.</li>
 * </ul>
 */
@Repository
public class JooqReportDefinitionRepository implements ReportDefinitionRepository {

    private static final Table<Record> TABLE = table("report_definitions");

    private final DSLContext dsl;
    private final ReportDefinitionCodec codec;

    public JooqReportDefinitionRepository(DSLContext dsl, ReportDefinitionCodec codec) {
        this.dsl = dsl;
        this.codec = codec;
    }

    @Override
    @Transactional
    public SavedReportDefinition create(SavedReportDefinition definition) {
        Long orgId = CurrentUserContext.resolveWriteOrganizationId(definition.organizationId());
        Long userId = CurrentUserContext.getCurrentUserId().orElse(null);
        OffsetDateTime now = OffsetDateTime.now();

        Record record = dsl.insertInto(TABLE)
                .set(field("organization_id", Long.class), orgId)
                .set(field("name", String.class), definition.name())
                .set(field("data_source", String.class), definition.dataSource())
                .set(field("definition", JSONB.class), JSONB.valueOf(codec.serialize(definition.definition())))
                .set(field("visibility", String.class), definition.visibility().code())
                .set(field("schedule_cron", String.class), definition.scheduleCron())
                .set(field("created_by", Long.class), userId)
                .set(field("updated_by", Long.class), userId)
                .set(field("created_at", OffsetDateTime.class), now)
                .set(field("updated_at", OffsetDateTime.class), now)
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Report definition was not created");
        }
        Long id = record.get(field("id", Long.class));
        return findById(id).orElseThrow(() -> new ReportExceptions.DefinitionNotFound(id));
    }

    @Override
    @Transactional
    public SavedReportDefinition update(SavedReportDefinition definition, long expectedVersion) {
        Long id = definition.id();
        // Confirm the row is visible to the caller first; a miss is a 404 (not a 409),
        // which also enforces cross-org isolation before any version comparison.
        SavedReportDefinition current = findById(id)
                .orElseThrow(() -> new ReportExceptions.DefinitionNotFound(id));

        Long userId = CurrentUserContext.getCurrentUserId().orElse(null);
        int updated = dsl.update(TABLE)
                .set(field("name", String.class), definition.name())
                .set(field("data_source", String.class), definition.dataSource())
                .set(field("definition", JSONB.class), JSONB.valueOf(codec.serialize(definition.definition())))
                .set(field("visibility", String.class), definition.visibility().code())
                .set(field("schedule_cron", String.class), definition.scheduleCron())
                .set(field("updated_by", Long.class), userId)
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(id))
                .and(visibleScope())
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        if (updated == 0) {
            throw new ReportExceptions.VersionConflict(
                    "Report definition " + id + " was modified concurrently; expected version "
                            + expectedVersion + " but stored version is " + current.version());
        }
        return findById(id).orElseThrow(() -> new ReportExceptions.DefinitionNotFound(id));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<SavedReportDefinition> findById(Long id) {
        return dsl.select()
                .from(TABLE)
                .where(field("id", Long.class).eq(id))
                .and(visibleScope())
                .fetchOptional(this::map);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SavedReportDefinition> findAll(int page, int size) {
        return dsl.select()
                .from(TABLE)
                .where(visibleScope())
                .and(field("visibility", String.class).ne(ReportVisibility.ARCHIVED.code()))
                .orderBy(field("id", Long.class).desc())
                .limit(size)
                .offset((long) page * size)
                .fetch(this::map);
    }

    @Override
    @Transactional(readOnly = true)
    public long count() {
        Long count = dsl.selectCount()
                .from(TABLE)
                .where(visibleScope())
                .and(field("visibility", String.class).ne(ReportVisibility.ARCHIVED.code()))
                .fetchOne(0, Long.class);
        return count == null ? 0 : count;
    }

    @Override
    @Transactional
    public boolean deleteById(Long id) {
        return dsl.deleteFrom(TABLE)
                .where(field("id", Long.class).eq(id))
                .and(visibleScope())
                .execute() > 0;
    }

    /**
     * The visibility + tenant predicate every read/mutation is confined to. Org
     * isolation is null-safe (super administrator reads cross-tenant); within a
     * tenant a non-superadmin sees org-shared definitions plus their own private
     * ones.
     */
    private Condition visibleScope() {
        Long effectiveOrg = CurrentUserContext.getEffectiveOrganizationId();
        Condition orgScope = JooqConditions.organizationScope(field("organization_id", Long.class), effectiveOrg);
        if (CurrentUserContext.isSuperAdmin()) {
            return orgScope;
        }
        Long userId = CurrentUserContext.getCurrentUserId().orElse(null);
        Condition sharedOrOwned = field("visibility", String.class).eq(ReportVisibility.ORG_SHARED.code())
                .or(field("created_by", Long.class).eq(userId));
        return orgScope.and(sharedOrOwned);
    }

    private SavedReportDefinition map(Record record) {
        JSONB payload = record.get(field("definition", JSONB.class));
        ReportDefinition definition = codec.deserialize(payload == null ? "{}" : payload.data());
        return new SavedReportDefinition(
                record.get(field("id", Long.class)),
                record.get(field("organization_id", Long.class)),
                record.get(field("name", String.class)),
                record.get(field("data_source", String.class)),
                definition,
                ReportVisibility.fromCode(record.get(field("visibility", String.class))),
                record.get(field("schedule_cron", String.class)),
                record.get(field("created_by", Long.class)),
                record.get(field("updated_by", Long.class)),
                record.get(field("created_at", OffsetDateTime.class)),
                record.get(field("updated_at", OffsetDateTime.class)),
                orZero(record.get(field("version", Long.class))));
    }

    private long orZero(Long value) {
        return value == null ? 0L : value;
    }
}
