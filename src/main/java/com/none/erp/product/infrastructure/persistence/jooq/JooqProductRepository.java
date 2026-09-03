package com.none.erp.product.infrastructure.persistence.jooq;

import com.none.erp.product.domain.exception.ProductAlreadyExistsException;
import com.none.erp.product.domain.model.Product;
import com.none.erp.product.domain.repository.ProductRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;
import static org.jooq.impl.DSL.lower;

@Repository
public class JooqProductRepository implements ProductRepository {

    private static final int IN_CLAUSE_CHUNK = 1000;

    private final DSLContext dsl;

    public JooqProductRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<Product> findByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.selectFrom(table("products"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToProduct);
    }

    @Override
    public List<Product> findAllByOrganizationId(Long organizationId,
                                                  int limit,
                                                  int offset,
                                                  String search,
                                                  Boolean active) {
        return dsl.selectFrom(table("products"))
                .where(buildFilter(organizationId, search, active))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch()
                .map(this::mapRecordToProduct);
    }

    @Override
    public List<Product> findAllForExport(Long organizationId, String search, Boolean active) {
        return dsl.selectFrom(table("products"))
                .where(buildFilter(organizationId, search, active))
                .orderBy(field("id", Long.class).asc())
                .fetch()
                .map(this::mapRecordToProduct);
    }

    @Override
    public long countByOrganizationId(Long organizationId, String search, Boolean active) {
        Long count = dsl.selectCount()
                .from(table("products"))
                .where(buildFilter(organizationId, search, active))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public boolean existsBySku(String sku) {
        return dsl.fetchExists(
                dsl.selectFrom(table("products"))
                        .where(field("sku", String.class).eq(sku))
        );
    }

    @Override
    public List<String> findExistingSkuValues(Collection<String> candidateSkus) {
        return matchingLowercasedValues(candidateSkus, chunk -> dsl.select(lower(field("sku", String.class)))
                .from(table("products"))
                .where(lower(field("sku", String.class)).in(chunk))
                .fetch());
    }

    @Override
    public List<String> findExistingNameValues(Long organizationId, Collection<String> candidateNames) {
        return matchingLowercasedValues(candidateNames, chunk -> dsl.select(lower(field("name", String.class)))
                .from(table("products"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(lower(field("name", String.class)).in(chunk))
                .fetch());
    }

    private List<String> matchingLowercasedValues(Collection<String> candidates,
                                                  java.util.function.Function<List<String>, List<? extends Record>> query) {
        List<String> normalized = candidates == null ? List.of() : candidates.stream()
                .filter(Objects::nonNull)
                .map(value -> value.toLowerCase(Locale.ROOT))
                .distinct()
                .toList();
        List<String> found = new ArrayList<>();
        for (int start = 0; start < normalized.size(); start += IN_CLAUSE_CHUNK) {
            List<String> chunk = normalized.subList(start, Math.min(start + IN_CLAUSE_CHUNK, normalized.size()));
            for (Record record : query.apply(chunk)) {
                found.add(record.get(0, String.class));
            }
        }
        return found;
    }

    @Override
    public Product create(Product product) {
        Record inserted;
        try {
            inserted = dsl.insertInto(table("products"))
                    .set(field("organization_id"), product.getOrganizationId())
                    .set(field("sku"), product.getSku())
                    .set(field("name"), product.getName())
                    .set(field("description"), product.getDescription())
                    .set(field("category_id"), product.getCategoryId())
                    .set(field("brand_id"), product.getBrandId())
                    .set(field("product_type"), product.getProductType())
                    .set(field("track_batch"), product.isTrackBatch())
                    .set(field("track_serial"), product.isTrackSerial())
                    .set(field("track_expiry"), product.isTrackExpiry())
                    .set(field("is_active"), product.isActive())
                    .set(field("version"), product.getVersion())
                    .set(field("weigh_in_product"), Boolean.TRUE.equals(product.isWeighInProduct()))
                    .set(field("weigh_in_product_id"), product.getWeighInProductId())
                    .set(field("tax_category_id"), product.getTaxCategoryId())
                    .set(field("created_at"), product.getCreatedAt())
                    .set(field("updated_at"), product.getUpdatedAt())
                    .set(field("created_by"), product.getCreatedBy())
                    .set(field("updated_by"), product.getUpdatedBy())
                    .returning(field("id", Long.class))
                    .fetchOne();
        } catch (DataAccessException ex) {
            throw translateInsertFailure(ex, product);
        }

        if (inserted == null) {
            throw new IllegalStateException("Product insert returned no row");
        }

        Long generatedId = inserted.get("id", Long.class);

        return new Product(
                generatedId,
                product.getOrganizationId(),
                product.getSku(),
                product.getName(),
                product.getDescription(),
                product.getCategoryId(),
                product.getBrandId(),
                product.getProductType(),
                product.isTrackBatch(),
                product.isTrackSerial(),
                product.isTrackExpiry(),
                product.isActive(),
                product.getVersion(),
                product.getCreatedAt(),
                product.getUpdatedAt(),
                product.getCreatedBy(),
                product.getUpdatedBy(),
                product.isWeighInProduct(),
                product.getWeighInProductId(),
                product.getTaxCategoryId()
        );
    }

    @Override
    public Optional<Product> update(Product product, Long expectedVersion) {
        int updated = dsl.update(table("products"))
                .set(field("name"), product.getName())
                                    .set(field("description"), product.getDescription())
                    .set(field("category_id"), product.getCategoryId())
                    .set(field("brand_id"), product.getBrandId())
                    .set(field("product_type"), product.getProductType())
                    .set(field("track_batch"), product.isTrackBatch())

                .set(field("track_serial"), product.isTrackSerial())
                .set(field("track_expiry"), product.isTrackExpiry())
                .set(field("is_active"), product.isActive())
                .set(field("weigh_in_product"), Boolean.TRUE.equals(product.isWeighInProduct()))
                .set(field("weigh_in_product_id"), product.getWeighInProductId())
                .set(field("tax_category_id"), product.getTaxCategoryId())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), product.getUpdatedAt())
                .set(field("updated_by"), product.getUpdatedBy())
                .where(field("id", Long.class).eq(product.getId()))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), product.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        if (updated != 1) {
            return Optional.empty();
        }

        return findByIdAndOrganizationId(product.getId(), product.getOrganizationId());
    }

    private RuntimeException translateInsertFailure(DataAccessException ex, Product product) {
        SQLException sqlException = findSqlException(ex);
        if (sqlException != null && "23505".equals(sqlException.getSQLState())) {
            return new ProductAlreadyExistsException(product.getSku());
        }
        return ex;
    }

    private SQLException findSqlException(Throwable throwable) {
        Throwable current = throwable;
        while (current != null && !(current instanceof SQLException)) {
            current = current.getCause();
        }
        return current instanceof SQLException sqle ? sqle : null;
    }

    private Condition buildFilter(Long organizationId, String search, Boolean active) {
        Condition condition = JooqConditions.organizationScope(field("organization_id", Long.class), organizationId);

        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim().toLowerCase() + "%";
            condition = condition.and(
                    lower(field("sku", String.class)).like(pattern.toLowerCase())
                            .or(lower(field("name", String.class)).like(pattern.toLowerCase()))
            );
        }

        if (active != null) {
            condition = condition.and(field("is_active", Boolean.class).eq(active));
        }

        return condition;
    }

    private Product mapRecordToProduct(Record record) {
        return new Product(
                record.get("id", Long.class),
                record.get("organization_id", Long.class),
                record.get("sku", String.class),
                record.get("name", String.class),
                record.get("description", String.class),
                record.get("category_id", Long.class),
                record.get("brand_id", Long.class),
                record.get("product_type", String.class),
                record.get("track_batch", Boolean.class),
                record.get("track_serial", Boolean.class),
                record.get("track_expiry", Boolean.class),
                record.get("is_active", Boolean.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class),
                record.get("updated_at", OffsetDateTime.class),
                record.get("created_by", Long.class),
                record.get("updated_by", Long.class),
                Boolean.TRUE.equals(record.get("weigh_in_product", Boolean.class)),
                record.get("weigh_in_product_id", Long.class),
                record.get("tax_category_id", Long.class)
        );
    }
}
