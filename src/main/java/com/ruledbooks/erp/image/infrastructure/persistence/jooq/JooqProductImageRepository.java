package com.ruledbooks.erp.image.infrastructure.persistence.jooq;

import com.ruledbooks.erp.image.domain.model.ProductImage;
import com.ruledbooks.erp.image.domain.repository.ProductImageRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqProductImageRepository implements ProductImageRepository {

    private final DSLContext dsl;

    public JooqProductImageRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean productExists(Long productId, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("products"))
                        .where(field("id", Long.class).eq(productId))
                        .and(field("organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public Optional<ProductImage> findById(Long id, Long organizationId) {
        return dsl.selectFrom(table("product_images"))
                .where(field("id", Long.class).eq(id))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .fetchOptional()
                .map(this::mapRecordToImage);
    }

    @Override
    public List<ProductImage> findByProductId(Long productId, Long organizationId) {
        return dsl.selectFrom(table("product_images"))
                .where(field("product_id", Long.class).eq(productId))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .orderBy(field("is_primary", Boolean.class).desc(), field("display_order", Integer.class).asc())
                .fetch()
                .map(this::mapRecordToImage);
    }

    @Override
    public ProductImage create(ProductImage image, Long organizationId) {
        Record inserted = dsl.insertInto(table("product_images"))
                .set(field("product_id"), image.getProductId())
                .set(field("uri"), image.getUri())
                .set(field("object_key"), image.getObjectKey())
                .set(field("content_type"), image.getContentType())
                .set(field("file_size_bytes"), image.getFileSizeBytes())
                .set(field("display_order"), image.getDisplayOrder())
                .set(field("is_primary"), image.isPrimary())
                .set(field("version"), image.getVersion())
                .set(field("created_at"), image.getCreatedAt())
                .returning(field("id", Long.class))
                .fetchOne();

        if (inserted == null) {
            throw new IllegalStateException("Product image insert returned no row");
        }

        return new ProductImage(
                inserted.get("id", Long.class),
                image.getProductId(),
                image.getUri(),
                image.getObjectKey(),
                image.getContentType(),
                image.getFileSizeBytes(),
                image.getDisplayOrder(),
                image.isPrimary(),
                image.getVersion(),
                image.getCreatedAt()
        );
    }

    @Override
    public Optional<ProductImage> updateMetadata(
            ProductImage image,
            Long organizationId,
            Long expectedVersion
    ) {
        int updated = dsl.update(table("product_images"))
                .set(field("display_order"), image.getDisplayOrder())
                .set(field("is_primary"), image.isPrimary())
                .set(field("version"), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(image.getId()))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();

        return updated == 1
                ? findById(image.getId(), organizationId)
                : Optional.empty();
    }

    @Override
    public boolean delete(Long id, Long organizationId, Long expectedVersion) {
        return dsl.deleteFrom(table("product_images"))
                .where(field("id", Long.class).eq(id))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute() == 1;
    }

    @Override
    public void demotePrimary(Long productId, Long organizationId) {
        dsl.update(table("product_images"))
                .set(field("is_primary"), false)
                .set(field("version"), field("version", Long.class).add(1L))
                .where(field("product_id", Long.class).eq(productId))
                .and(field("is_primary", Boolean.class).eq(true))
                .and(organizationProductCondition(field("product_id", Long.class), organizationId))
                .execute();
    }

    private Condition organizationProductCondition(
            org.jooq.Field<Long> productIdField,
            Long organizationId
    ) {
        return productIdField.in(
                select(field("id", Long.class))
                        .from(table("products"))
                        .where(field("organization_id", Long.class).eq(organizationId))
        );
    }

    private ProductImage mapRecordToImage(Record record) {
        return new ProductImage(
                record.get("id", Long.class),
                record.get("product_id", Long.class),
                record.get("uri", String.class),
                record.get("object_key", String.class),
                record.get("content_type", String.class),
                record.get("file_size_bytes", Long.class),
                record.get("display_order", Integer.class),
                record.get("is_primary", Boolean.class),
                record.get("version", Long.class),
                record.get("created_at", OffsetDateTime.class)
        );
    }
}
