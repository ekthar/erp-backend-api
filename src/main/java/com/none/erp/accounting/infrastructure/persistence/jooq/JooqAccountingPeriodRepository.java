package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.AccountingPeriod;
import com.none.erp.accounting.domain.repository.AccountingPeriodRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

/**
 * jOOQ adapter for accounting_periods (plain-DSL style, org-scoped everywhere).
 * Uniqueness violations on (organization_id, start_date) surface as
 * {@code AccountingExceptions.AlreadyExists}.
 */
@Repository
public class JooqAccountingPeriodRepository implements AccountingPeriodRepository {

    private final DSLContext dsl;

    public JooqAccountingPeriodRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<AccountingPeriod> findPeriod(Long id, Long organizationId) {
        Record row = dsl.select().from(table("accounting_periods"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapPeriod);
    }

    @Override
    public Optional<AccountingPeriod> findPeriodCovering(Long organizationId, LocalDate date) {
        if (date == null) {
            return Optional.empty();
        }
        Record row = dsl.select().from(table("accounting_periods"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("start_date", LocalDate.class).le(date))
                .and(field("end_date", LocalDate.class).ge(date))
                .orderBy(field("start_date", LocalDate.class).desc())
                .limit(1)
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapPeriod);
    }

    @Override
    public boolean overlapsPeriod(Long organizationId, LocalDate start, LocalDate end, Long excludeId) {
        var condition = field("organization_id", Long.class).eq(organizationId)
                .and(field("start_date", LocalDate.class).le(end))
                .and(field("end_date", LocalDate.class).ge(start));
        if (excludeId != null) {
            condition = condition.and(field("id", Long.class).ne(excludeId));
        }
        return dsl.fetchExists(selectOne().from(table("accounting_periods")).where(condition));
    }

    @Override
    public List<AccountingPeriod> listPeriods(Long organizationId, int limit, int offset) {
        return dsl.select().from(table("accounting_periods"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("start_date", LocalDate.class).desc())
                .limit(limit).offset(offset)
                .fetch().map(this::mapPeriod);
    }

    @Override
    public long countPeriods(Long organizationId) {
        Long count = dsl.selectCount().from(table("accounting_periods"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public AccountingPeriod createPeriod(AccountingPeriod period) {
        try {
            Record inserted = dsl.insertInto(table("accounting_periods"))
                    .set(field("organization_id"), period.getOrganizationId())
                    .set(field("period_name"), period.getPeriodName())
                    .set(field("start_date"), period.getStartDate())
                    .set(field("end_date"), period.getEndDate())
                    .set(field("status"), period.getStatus())
                    .set(field("version"), period.getVersion())
                    .set(field("created_at"), period.getCreatedAt())
                    .set(field("updated_at"), period.getUpdatedAt())
                    .set(field("created_by"), period.getCreatedBy())
                    .set(field("updated_by"), period.getUpdatedBy())
                    // returning() on a plain table yields no RETURNING clause (see JooqAccountRepository).
                    .returning(field("id", Long.class)).fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Accounting period insert returned no row");
            }
            return findPeriod(inserted.get(field("id", Long.class)), period.getOrganizationId())
                    .orElseThrow(() -> new IllegalStateException("Accounting period was not reloaded after insert"));
        } catch (DataAccessException ex) {
            if (JooqAccountingSupport.isUniqueViolation(ex)) {
                throw new AccountingExceptions.PeriodExists(
                        "An accounting period already starts on " + period.getStartDate() + " in this organization");
            }
            throw ex;
        }
    }

    @Override
    public Optional<AccountingPeriod> updatePeriodStatus(Long id, Long organizationId, String newStatus,
                                                         Long expectedVersion, Long closedBy,
                                                         OffsetDateTime closedAt) {
        int updated = dsl.update(table("accounting_periods"))
                .set(field("status"), newStatus)
                .set(field("closed_by"), closedBy)
                .set(field("closed_at"), closedAt)
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), OffsetDateTime.now())
                .set(field("updated_by"), closedBy)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findPeriod(id, organizationId) : Optional.empty();
    }

    @Override
    public boolean existsLockedPeriodStartingAfter(Long organizationId, LocalDate startDate) {
        return dsl.fetchExists(selectOne().from(table("accounting_periods"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq(AccountingPeriod.STATUS_LOCKED))
                .and(field("start_date", LocalDate.class).gt(startDate)));
    }

    @Override
    public boolean existsClosedOrLockedPeriodEndingAfter(Long organizationId, LocalDate endDate) {
        return dsl.fetchExists(selectOne().from(table("accounting_periods"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).in(AccountingPeriod.STATUS_CLOSED, AccountingPeriod.STATUS_LOCKED))
                .and(field("end_date", LocalDate.class).gt(endDate)));
    }

    private AccountingPeriod mapPeriod(Record row) {
        return new AccountingPeriod(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("period_name", String.class), row.get("start_date", LocalDate.class),
                row.get("end_date", LocalDate.class), row.get("status", String.class),
                row.get("closed_by", Long.class), row.get("closed_at", OffsetDateTime.class),
                row.get("version", Long.class), row.get("created_at", OffsetDateTime.class),
                row.get("updated_at", OffsetDateTime.class), row.get("created_by", Long.class),
                row.get("updated_by", Long.class));
    }
}
