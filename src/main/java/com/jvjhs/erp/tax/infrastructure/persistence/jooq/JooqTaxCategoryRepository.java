package com.jvjhs.erp.tax.infrastructure.persistence.jooq;

import com.jvjhs.erp.tax.domain.model.TaxCategory;
import com.jvjhs.erp.tax.domain.repository.TaxCategoryRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqTaxCategoryRepository implements TaxCategoryRepository {

    private final DSLContext dsl;

    public JooqTaxCategoryRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public TaxCategory create(Long organizationId, String code, String name, String hsnSac) {
        Record record = dsl.insertInto(table("tax_categories"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("code", String.class), code)
                .set(field("name", String.class), name)
                .set(field("hsn_sac", String.class), hsnSac)
                .set(field("is_active", Boolean.class), true)
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Tax category was not created");
        }
        return findById(organizationId, record.get(field("id", Long.class))).orElseThrow();
    }

    @Override
    public Optional<TaxCategory> findById(Long organizationId, Long id) {
        return dsl.select()
                .from(table("tax_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::map);
    }

    @Override
    public List<TaxCategory> findAllByOrganizationId(Long organizationId) {
        return dsl.select()
                .from(table("tax_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("id", Long.class).desc())
                .fetch(this::map);
    }

    @Override
    public boolean deactivate(Long organizationId, Long id, Long expectedVersion) {
        return dsl.update(table("tax_categories"))
                .set(field("is_active", Boolean.class), false)
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(id))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute() == 1;
    }

    @Override
    public boolean existsByCode(Long organizationId, String code) {
        return dsl.fetchExists(dsl.selectOne()
                .from(table("tax_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("code", String.class).eq(code)));
    }

    @Override
    public boolean activeCategoryExists(Long organizationId, Long categoryId) {
        return dsl.fetchExists(dsl.selectOne()
                .from(table("tax_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(categoryId))
                .and(field("is_active", Boolean.class).eq(true)));
    }

    private TaxCategory map(Record record) {
        return new TaxCategory(
                record.get(field("id", Long.class)),
                record.get(field("organization_id", Long.class)),
                record.get(field("code", String.class)),
                record.get(field("name", String.class)),
                record.get(field("hsn_sac", String.class)),
                Boolean.TRUE.equals(record.get(field("is_active", Boolean.class))),
                record.get(field("version", Long.class)));
    }
}
