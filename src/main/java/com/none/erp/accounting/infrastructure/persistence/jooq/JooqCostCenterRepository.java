package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.CostCenter;
import com.none.erp.accounting.domain.model.CostCenterReportRow;
import com.none.erp.accounting.domain.repository.CostCenterRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.sum;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqCostCenterRepository implements CostCenterRepository {

    private final DSLContext dsl;

    public JooqCostCenterRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean existsCostCenterCode(String code, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("cost_centers"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code)));
    }

    @Override
    public boolean existsCostCenterId(Long id, Long organizationId) {
        return dsl.fetchExists(selectOne().from(table("cost_centers"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)));
    }

    @Override
    public Optional<CostCenter> findCostCenter(Long id, Long organizationId) {
        Record row = dsl.select().from(table("cost_centers"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapCostCenter);
    }

    @Override
    public List<CostCenter> listCostCenters(Long organizationId, int limit, int offset) {
        return dsl.select().from(table("cost_centers"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("code", String.class).asc())
                .limit(limit).offset(offset)
                .fetch().map(this::mapCostCenter);
    }

    @Override
    public long countCostCenters(Long organizationId) {
        Long count = dsl.selectCount().from(table("cost_centers"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public CostCenter createCostCenter(CostCenter c) {
        try {
            Record inserted = dsl.insertInto(table("cost_centers"))
                    .set(field("organization_id"), c.getOrganizationId())
                    .set(field("parent_id"), c.getParentId())
                    .set(field("code"), c.getCode())
                    .set(field("name"), c.getName())
                    .set(field("is_active"), c.isActive())
                    .set(field("version"), c.getVersion())
                    .set(field("created_at"), c.getCreatedAt())
                    .set(field("updated_at"), c.getUpdatedAt())
                    .set(field("created_by"), c.getCreatedBy())
                    .set(field("updated_by"), c.getUpdatedBy())
                    // returning() on a plain table yields no RETURNING clause (see JooqAccountRepository).
                    .returning(field("id", Long.class)).fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Cost center insert returned no row");
            }
            return findCostCenter(inserted.get(field("id", Long.class)), c.getOrganizationId())
                    .orElseThrow(() -> new IllegalStateException("Cost center was not reloaded after insert"));
        } catch (DataAccessException ex) {
            if (JooqAccountingSupport.isUniqueViolation(ex)) {
                throw new AccountingExceptions.AlreadyExists(c.getCode());
            }
            throw ex;
        }
    }

    @Override
    public Optional<CostCenter> updateCostCenter(CostCenter c, Long expectedVersion) {
        int updated = dsl.update(table("cost_centers"))
                .set(field("parent_id"), c.getParentId())
                .set(field("name"), c.getName())
                .set(field("is_active"), c.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), c.getUpdatedAt())
                .set(field("updated_by"), c.getUpdatedBy())
                .where(field("id", Long.class).eq(c.getId()))
                .and(field("organization_id", Long.class).eq(c.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findCostCenter(c.getId(), c.getOrganizationId()) : Optional.empty();
    }

    @Override
    public boolean deleteCostCenter(Long id, Long organizationId) {
        return dsl.deleteFrom(table("cost_centers"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .execute() == 1;
    }

    @Override
    public boolean hasJournalLines(Long costCenterId, Long organizationId) {
        return costCenterId != null && dsl.fetchExists(selectOne()
                .from(table("journal_entry_lines"))
                .join(table("journal_entries"))
                .on(field("journal_entry_lines.journal_entry_id", Long.class)
                        .eq(field("journal_entries.id", Long.class)))
                .where(field("journal_entry_lines.cost_center_id", Long.class).eq(costCenterId))
                .and(field("journal_entries.organization_id", Long.class).eq(organizationId)));
    }

    @Override
    public List<CostCenterReportRow> costCenterReport(Long organizationId, Long costCenterId,
                                                      LocalDate from, LocalDate to) {
        return dsl.select(
                        field("journal_entry_lines.account_id", Long.class).as("account_id"),
                        field("accounts.code", String.class).as("account_code"),
                        field("accounts.name", String.class).as("account_name"),
                        sum(field("journal_entry_lines.debit", BigDecimal.class)).as("total_debit"),
                        sum(field("journal_entry_lines.credit", BigDecimal.class)).as("total_credit"))
                .from(table("journal_entry_lines"))
                .join(table("journal_entries"))
                .on(field("journal_entry_lines.journal_entry_id", Long.class)
                        .eq(field("journal_entries.id", Long.class)))
                .join(table("accounts"))
                .on(field("journal_entry_lines.account_id", Long.class).eq(field("accounts.id", Long.class)))
                .where(field("journal_entries.organization_id", Long.class).eq(organizationId))
                .and(field("journal_entries.status", String.class).eq("POSTED"))
                .and(field("journal_entries.entry_date", LocalDate.class).ge(from))
                .and(field("journal_entries.entry_date", LocalDate.class).le(to))
                .and(field("journal_entry_lines.cost_center_id", Long.class).eq(costCenterId))
                .groupBy(field("journal_entry_lines.account_id", Long.class),
                        field("accounts.code", String.class),
                        field("accounts.name", String.class))
                .orderBy(field("accounts.code", String.class).asc())
                .fetch(r -> new CostCenterReportRow(
                        r.get("account_id", Long.class),
                        r.get("account_code", String.class),
                        r.get("account_name", String.class),
                        r.get("total_debit", BigDecimal.class),
                        r.get("total_credit", BigDecimal.class)));
    }

    private CostCenter mapCostCenter(Record row) {
        return new CostCenter(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("parent_id", Long.class), row.get("code", String.class), row.get("name", String.class),
                Boolean.TRUE.equals(row.get("is_active", Boolean.class)), row.get("version", Long.class),
                row.get("created_at", java.time.OffsetDateTime.class),
                row.get("updated_at", java.time.OffsetDateTime.class),
                row.get("created_by", Long.class), row.get("updated_by", Long.class));
    }
}
