package com.none.erp.pricing.infrastructure.persistence.jooq;

import com.none.erp.pricing.domain.model.PricingModels.PriceItem;
import com.none.erp.pricing.domain.model.PricingModels.PriceList;
import com.none.erp.pricing.domain.repository.PricingRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.*;

@Repository
public class JooqPricingRepository implements PricingRepository {
    private static final Table<Record> PRICE_LISTS = table("price_lists");
    private static final Table<Record> ITEMS = table("price_list_items");
    private static final Table<Record> STORES = table("stores");
    private static final Table<Record> GROUPS = table("customer_groups");
    private final DSLContext dsl;

    public JooqPricingRepository(DSLContext dsl) { this.dsl = dsl; }

    @Override public boolean priceListCodeExists(Long organizationId, String code, Long excludingId) {
        Condition c = field("organization_id", Long.class).eq(organizationId).and(field("code", String.class).eq(code));
        if (excludingId != null) c = c.and(field("id", Long.class).ne(excludingId));
        return dsl.fetchExists(selectOne().from(PRICE_LISTS).where(c));
    }

    @Override public boolean storeBelongsToOrganization(Long organizationId, Long storeId) {
        return dsl.fetchExists(selectOne().from(STORES).where(field("id", Long.class).eq(storeId)).and(field("organization_id", Long.class).eq(organizationId)));
    }

    @Override @Transactional public PriceList createPriceList(PriceList p) {
        Record r = dsl.insertInto(PRICE_LISTS)
                .set(field("organization_id", Long.class), p.organizationId()).set(field("store_id", Long.class), p.storeId())
                .set(field("code", String.class), p.code()).set(field("name", String.class), p.name()).set(field("currency", String.class), p.currency())
                .set(field("tax_inclusive", Boolean.class), p.taxInclusive()).set(field("valid_from", OffsetDateTime.class), p.validFrom()).set(field("valid_to", OffsetDateTime.class), p.validTo())
                .set(field("is_active", Boolean.class), p.active()).set(field("version", Long.class), 0L)
                .set(field("created_at", OffsetDateTime.class), p.createdAt()).set(field("updated_at", OffsetDateTime.class), p.updatedAt())
                .returning(field("id", Long.class)).fetchOne();
        if (r == null) throw new IllegalStateException("Price list was not created");
        return findPriceList(p.organizationId(), r.get(field("id", Long.class))).orElseThrow();
    }

    @Override public Optional<PriceList> findPriceList(Long organizationId, Long id) {
        return dsl.select().from(PRICE_LISTS).where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)).and(field("id", Long.class).eq(id)).fetchOptional(this::mapList);
    }
    @Override public Optional<PricingRepository.ProductClassification> findProductClassification(Long organizationId, Long productId) { var category = field("category_id", Long.class); var brand = field("brand_id", Long.class); return dsl.select(category, brand).from(table("products")).where(field("organization_id", Long.class).eq(organizationId)).and(field("id", Long.class).eq(productId)).fetchOptional(r -> new PricingRepository.ProductClassification(r.get(category), r.get(brand))); }
    @Override public Optional<PriceList> findByStoreAndId(Long organizationId, Long storeId, Long id) {
        return dsl.select().from(PRICE_LISTS).where(field("organization_id", Long.class).eq(organizationId)).and(field("store_id", Long.class).eq(storeId)).and(field("id", Long.class).eq(id)).fetchOptional(this::mapList);
    }
    @Override public List<PriceList> findPriceLists(Long organizationId, int limit, int offset) {
        return dsl.select().from(PRICE_LISTS).where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)).orderBy(field("id", Long.class).desc()).limit(limit).offset(offset).fetch(this::mapList);
    }
    @Override public long countPriceLists(Long organizationId) { Long n = dsl.selectCount().from(PRICE_LISTS).where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId)).fetchOne(0, Long.class); return n == null ? 0 : n; }
    @Override public Optional<PriceList> updatePriceList(PriceList p, Long expectedVersion) {
        int n = dsl.update(PRICE_LISTS).set(field("name", String.class), p.name()).set(field("currency", String.class), p.currency())
                .set(field("tax_inclusive", Boolean.class), p.taxInclusive()).set(field("valid_from", OffsetDateTime.class), p.validFrom()).set(field("valid_to", OffsetDateTime.class), p.validTo())
                .set(field("is_active", Boolean.class), p.active()).set(field("updated_at", OffsetDateTime.class), p.updatedAt()).set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(p.id())).and(field("organization_id", Long.class).eq(p.organizationId())).and(field("version", Long.class).eq(expectedVersion)).execute();
        return n == 0 ? Optional.empty() : findPriceList(p.organizationId(), p.id());
    }
    @Override public boolean itemScopeExists(Long organizationId, Long priceListId, Long productId, Long variantId, Long unitId, Long batchId, BigDecimal minQty, Long excludingId) {
        Condition c = field("price_list_id", Long.class).eq(priceListId).and(field("product_id", Long.class).eq(productId)).and(field("product_unit_id", Long.class).eq(unitId)).and(field("min_qty", BigDecimal.class).eq(minQty))
                .and(field("price_lists.organization_id", Long.class).eq(organizationId));
        c = c.and(variantId == null ? field("product_variant_id").isNull() : field("product_variant_id", Long.class).eq(variantId));
        c = c.and(batchId == null ? field("product_batch_id").isNull() : field("product_batch_id", Long.class).eq(batchId));
        if (excludingId != null) c = c.and(field("price_list_items.id", Long.class).ne(excludingId));
        return dsl.fetchExists(selectOne().from(ITEMS).join(PRICE_LISTS).on(field("price_list_items.price_list_id", Long.class).eq(field("price_lists.id", Long.class))).where(c));
    }
    @Override @Transactional public PriceItem createItem(Long organizationId, PriceItem item) {
        Record r = dsl.insertInto(ITEMS).set(field("price_list_id", Long.class), item.priceListId()).set(field("product_id", Long.class), item.productId())
                .set(field("product_variant_id", Long.class), item.productVariantId()).set(field("product_unit_id", Long.class), item.productUnitId()).set(field("product_batch_id", Long.class), item.productBatchId())
                .set(field("price", BigDecimal.class), item.price()).set(field("min_qty", BigDecimal.class), item.minQty()).set(field("max_qty", BigDecimal.class), item.maxQty())
                .set(field("version", Long.class), 0L).set(field("created_at", OffsetDateTime.class), item.createdAt()).set(field("updated_at", OffsetDateTime.class), item.updatedAt())
                .returning(field("id", Long.class)).fetchOne();
        if (r == null) throw new IllegalStateException("Price item was not created");
        return findItem(organizationId, item.priceListId(), r.get(field("id", Long.class))).orElseThrow();
    }
    @Override public Optional<PriceItem> updateItem(Long organizationId, PriceItem item, Long expectedVersion) {
        int n = dsl.update(ITEMS).set(field("price", BigDecimal.class), item.price()).set(field("min_qty", BigDecimal.class), item.minQty()).set(field("max_qty", BigDecimal.class), item.maxQty()).set(field("updated_at", OffsetDateTime.class), item.updatedAt()).set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(item.id())).and(field("price_list_id", Long.class).eq(item.priceListId())).and(field("version", Long.class).eq(expectedVersion))
                .and(field("price_list_id", Long.class).in(select(field("id", Long.class)).from(PRICE_LISTS).where(field("organization_id", Long.class).eq(organizationId)))).execute();
        return n == 0 ? Optional.empty() : findItem(organizationId, item.priceListId(), item.id());
    }
    @Override public Optional<Long> findCustomerGroupPriceList(Long organizationId, Long customerGroupId) {
        return dsl.select(field("price_list_id", Long.class)).from(GROUPS).where(field("organization_id", Long.class).eq(organizationId)).and(field("id", Long.class).eq(customerGroupId)).fetchOptional(field("price_list_id", Long.class));
    }
    @Override public Optional<BigDecimal> findCustomerGroupDiscount(Long organizationId, Long customerGroupId) {
        return dsl.select(field("discount_percent", BigDecimal.class)).from(GROUPS).where(field("organization_id", Long.class).eq(organizationId)).and(field("id", Long.class).eq(customerGroupId)).fetchOptional(field("discount_percent", BigDecimal.class));
    }
    @Override public Optional<PriceItem> findApplicableItem(Long organizationId, Long storeId, Long productId, Long variantId, Long unitId, BigDecimal quantity, OffsetDateTime at, Long groupPriceListId) {
        Condition scope = field("price_lists.store_id", Long.class).eq(storeId).or(field("price_lists.store_id", Long.class).isNull());
        if (groupPriceListId != null) scope = scope.or(field("price_lists.id", Long.class).eq(groupPriceListId));
        Condition c = field("price_lists.organization_id", Long.class).eq(organizationId).and(field("price_lists.is_active", Boolean.class).eq(true)).and(scope)
                .and((field("price_lists.valid_from", OffsetDateTime.class).isNull()).or(field("price_lists.valid_from", OffsetDateTime.class).le(at)))
                .and((field("price_lists.valid_to", OffsetDateTime.class).isNull()).or(field("price_lists.valid_to", OffsetDateTime.class).gt(at)))
                .and(field("price_list_items.product_id", Long.class).eq(productId)).and(field("price_list_items.product_unit_id", Long.class).eq(unitId))
                .and((field("price_list_items.product_variant_id", Long.class).isNull()).or(field("price_list_items.product_variant_id", Long.class).eq(variantId)))
                .and(field("price_list_items.min_qty", BigDecimal.class).le(quantity)).and((field("price_list_items.max_qty", BigDecimal.class).isNull()).or(field("price_list_items.max_qty", BigDecimal.class).ge(quantity)));
        return dsl.select().from(ITEMS).join(PRICE_LISTS).on(field("price_list_items.price_list_id", Long.class).eq(field("price_lists.id", Long.class))).where(c).orderBy(case_().when(field("price_lists.store_id", Long.class).eq(storeId), 0).when(groupPriceListId == null ? falseCondition() : field("price_lists.id", Long.class).eq(groupPriceListId), 1).otherwise(2).asc(), field("price_list_items.product_variant_id").isNotNull().desc(), field("price_list_items.min_qty", BigDecimal.class).desc()).limit(1).fetchOptional(this::mapItem);
    }

    private Optional<PriceItem> findItem(Long org, Long list, Long id) { return dsl.select().from(ITEMS).join(PRICE_LISTS).on(field("price_list_items.price_list_id", Long.class).eq(field("price_lists.id", Long.class))).where(field("price_lists.organization_id", Long.class).eq(org)).and(field("price_list_items.price_list_id", Long.class).eq(list)).and(field("price_list_items.id", Long.class).eq(id)).fetchOptional(this::mapItem); }
    private PriceList mapList(Record r) { Long id = r.get(field("price_lists.id", Long.class)); return new PriceList(id, r.get(field("price_lists.organization_id", Long.class)), r.get(field("price_lists.store_id", Long.class)), r.get(field("price_lists.code", String.class)), r.get(field("price_lists.name", String.class)), r.get(field("price_lists.currency", String.class)), Boolean.TRUE.equals(r.get(field("price_lists.tax_inclusive", Boolean.class))), r.get(field("price_lists.valid_from", OffsetDateTime.class)), r.get(field("price_lists.valid_to", OffsetDateTime.class)), Boolean.TRUE.equals(r.get(field("price_lists.is_active", Boolean.class))), r.get(field("price_lists.version", Long.class)), r.get(field("price_lists.created_at", OffsetDateTime.class)), r.get(field("price_lists.updated_at", OffsetDateTime.class)), findItems(id)); }
    private List<PriceItem> findItems(Long listId) { return dsl.select().from(ITEMS).where(field("price_list_id", Long.class).eq(listId)).orderBy(field("min_qty", BigDecimal.class).asc()).fetch(this::mapItem); }
    private PriceItem mapItem(Record r) { return new PriceItem(value(r, field("price_list_items.id", Long.class), field("id", Long.class)), value(r, field("price_list_items.price_list_id", Long.class), field("price_list_id", Long.class)), value(r, field("price_list_items.product_id", Long.class), field("product_id", Long.class)), value(r, field("price_list_items.product_variant_id", Long.class), field("product_variant_id", Long.class)), value(r, field("price_list_items.product_unit_id", Long.class), field("product_unit_id", Long.class)), value(r, field("price_list_items.product_batch_id", Long.class), field("product_batch_id", Long.class)), value(r, field("price_list_items.price", BigDecimal.class), field("price", BigDecimal.class)), value(r, field("price_list_items.min_qty", BigDecimal.class), field("min_qty", BigDecimal.class)), value(r, field("price_list_items.max_qty", BigDecimal.class), field("max_qty", BigDecimal.class)), value(r, field("price_list_items.version", Long.class), field("version", Long.class)), value(r, field("price_list_items.created_at", OffsetDateTime.class), field("created_at", OffsetDateTime.class)), value(r, field("price_list_items.updated_at", OffsetDateTime.class), field("updated_at", OffsetDateTime.class))); }
    private <T> T value(Record r, Field<T> qualified, Field<T> plain) { T v = r.get(qualified); return v == null ? r.get(plain) : v; }
}
