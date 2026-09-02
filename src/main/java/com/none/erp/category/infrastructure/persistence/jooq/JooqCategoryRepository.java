package com.none.erp.category.infrastructure.persistence.jooq;

import com.none.erp.category.domain.exception.CategoryExceptions;
import com.none.erp.category.domain.model.Category;
import com.none.erp.category.domain.repository.CategoryRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.jooq.impl.DSL.*;

@Repository
public class JooqCategoryRepository implements CategoryRepository {
    private final DSLContext dsl;
    public JooqCategoryRepository(DSLContext dsl) { this.dsl = dsl; }

    public Optional<Category> findByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.selectFrom(table("product_categories"))
                .where(field("id", Long.class).eq(id)).and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOptional().map(this::map);
    }
    public List<Category> findAllByOrganizationId(Long organizationId, int limit, int offset, String search) {
        return dsl.selectFrom(table("product_categories")).where(filter(organizationId, search))
                .orderBy(field("id", Long.class).desc()).limit(limit).offset(offset).fetch().map(this::map);
    }
    public long countByOrganizationId(Long organizationId, String search) {
        Long count = dsl.selectCount().from(table("product_categories")).where(filter(organizationId, search))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }
    public Optional<Category> findByCodeAndOrganizationId(String code, Long organizationId) {
        return dsl.selectFrom(table("product_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(lower(field("code", String.class)).eq(code.toLowerCase(Locale.ROOT)))
                .fetchOptional().map(this::map);
    }

    public List<Category> findByNameAndOrganizationId(String name, Long organizationId) {
        return dsl.selectFrom(table("product_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(lower(field("name", String.class)).eq(name.toLowerCase(Locale.ROOT)))
                .orderBy(field("id", Long.class).asc())
                .fetch().map(this::map);
    }

    public List<Category> findAllForLookup(Long organizationId) {
        return dsl.selectFrom(table("product_categories"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("id", Long.class).asc())
                .fetch().map(this::map);
    }

    public boolean existsByCodeAndOrganizationId(String code, Long organizationId) {
        return dsl.fetchExists(dsl.selectFrom(table("product_categories"))
                .where(field("organization_id", Long.class).eq(organizationId)).and(field("code", String.class).eq(code)));
    }
    public boolean existsByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.fetchExists(dsl.selectFrom(table("product_categories"))
                .where(field("id", Long.class).eq(id)).and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)));
    }
    public Category create(Category category) {
        try {
            Record inserted = dsl.insertInto(table("product_categories"))
                    .set(field("organization_id"), category.getOrganizationId()).set(field("parent_id"), category.getParentId())
                    .set(field("code"), category.getCode()).set(field("name"), category.getName())
                    .set(field("is_active"), category.isActive()).set(field("version"), category.getVersion())
                    .set(field("created_at"), category.getCreatedAt()).set(field("updated_at"), category.getUpdatedAt())
                    .set(field("created_by"), category.getCreatedBy()).set(field("updated_by"), category.getUpdatedBy())
                    .returning(field("id", Long.class)).fetchOne();
            if (inserted == null) throw new IllegalStateException("Category insert returned no row");
            return new Category(inserted.get("id", Long.class), category.getOrganizationId(), category.getParentId(), category.getCode(),
                    category.getName(), category.isActive(), category.getVersion(), category.getCreatedAt(), category.getUpdatedAt(),
                    category.getCreatedBy(), category.getUpdatedBy());
        } catch (DataAccessException ex) {
            if (isUniqueViolation(ex)) throw new CategoryExceptions.AlreadyExists(category.getCode());
            throw ex;
        }
    }
    public Optional<Category> update(Category category, Long expectedVersion) {
        int updated = dsl.update(table("product_categories")).set(field("parent_id"), category.getParentId())
                .set(field("name"), category.getName()).set(field("is_active"), category.isActive()).set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), category.getUpdatedAt()).set(field("updated_by"), category.getUpdatedBy()).where(field("id", Long.class).eq(category.getId()))
                .and(field("organization_id", Long.class).eq(category.getOrganizationId())).and(field("version", Long.class).eq(expectedVersion)).execute();
        return updated == 1 ? findByIdAndOrganizationId(category.getId(), category.getOrganizationId()) : Optional.empty();
    }
    private Condition filter(Long organizationId, String search) {
        Condition condition = JooqConditions.organizationScope(field("organization_id", Long.class), organizationId);
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            Condition searchMatch = lower(field("code", String.class)).like(pattern.toLowerCase())
                    .or(lower(field("name", String.class)).like(pattern.toLowerCase()));
            condition = condition.and(searchMatch);
        }
        return condition;
    }
    private boolean isUniqueViolation(DataAccessException ex) {
        SQLException sql = findSqlException(ex);
        return sql != null && "23505".equals(sql.getSQLState());
    }
    private SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && !(current instanceof SQLException)) current = current.getCause();
        return current instanceof SQLException sql ? sql : null;
    }
    private Category map(Record record) {
        return new Category(record.get("id", Long.class), record.get("organization_id", Long.class), record.get("parent_id", Long.class),
                record.get("code", String.class), record.get("name", String.class), record.get("is_active", Boolean.class),
                record.get("version", Long.class), record.get("created_at", OffsetDateTime.class), record.get("updated_at", OffsetDateTime.class),
                record.get("created_by", Long.class), record.get("updated_by", Long.class));
    }
}
