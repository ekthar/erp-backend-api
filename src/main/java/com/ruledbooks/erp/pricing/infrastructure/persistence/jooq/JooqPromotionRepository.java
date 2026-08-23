package com.ruledbooks.erp.pricing.infrastructure.persistence.jooq;

import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Promotion;
import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Reward;
import com.ruledbooks.erp.pricing.domain.model.PromotionModels.Rule;
import com.ruledbooks.erp.pricing.domain.repository.PromotionRepository;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSONB;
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
public class JooqPromotionRepository implements PromotionRepository {
    private static final Table<Record> PROMOTIONS = table("promotions");
    private static final Table<Record> RULES = table("promotion_rules");
    private static final Table<Record> REWARDS = table("promotion_rewards");
    private final DSLContext dsl;
    public JooqPromotionRepository(DSLContext dsl) { this.dsl = dsl; }

    @Override public boolean codeExists(Long org, String code, Long excludingId) {
        var c = field("organization_id", Long.class).eq(org).and(field("code", String.class).eq(code));
        if (excludingId != null) c = c.and(field("id", Long.class).ne(excludingId));
        return dsl.fetchExists(selectOne().from(PROMOTIONS).where(c));
    }
    @Override @Transactional public Promotion create(Promotion p) {
        Record r = dsl.insertInto(PROMOTIONS).set(field("organization_id", Long.class), p.organizationId()).set(field("code", String.class), p.code()).set(field("name", String.class), p.name()).set(field("promotion_type", String.class), p.promotionType()).set(field("priority", Integer.class), p.priority()).set(field("valid_from", OffsetDateTime.class), p.validFrom()).set(field("valid_to", OffsetDateTime.class), p.validTo()).set(field("is_exclusive", Boolean.class), p.exclusive()).set(field("is_active", Boolean.class), p.active()).set(field("stacking_mode", String.class), p.stackingMode()).set(field("usage_limit", Long.class), p.usageLimit()).set(field("redemption_count", Long.class), 0L).set(field("version", Long.class), 0L).set(field("created_at", OffsetDateTime.class), OffsetDateTime.now()).set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now()).returning(field("id", Long.class)).fetchOne();
        if (r == null) throw new IllegalStateException("Promotion was not created"); Long id = r.get(field("id", Long.class)); replaceChildren(id, p.rules(), p.rewards()); return findById(p.organizationId(), id).orElseThrow();
    }
    @Override public Optional<Promotion> findById(Long org, Long id) { return dsl.select().from(PROMOTIONS).where(field("organization_id", Long.class).eq(org)).and(field("id", Long.class).eq(id)).fetchOptional(this::map); }
    @Override public List<Promotion> findAll(Long org, int limit, int offset) { return dsl.select().from(PROMOTIONS).where(field("organization_id", Long.class).eq(org)).orderBy(field("priority", Integer.class).asc(), field("id", Long.class).desc()).limit(limit).offset(offset).fetch(this::map); }
    @Override public long count(Long org) { Long n = dsl.selectCount().from(PROMOTIONS).where(field("organization_id", Long.class).eq(org)).fetchOne(0, Long.class); return n == null ? 0 : n; }
    @Override public List<Promotion> findActive(Long org, OffsetDateTime at) { return dsl.select().from(PROMOTIONS).where(field("organization_id", Long.class).eq(org)).and(field("is_active", Boolean.class).eq(true)).and(field("valid_from", OffsetDateTime.class).le(at)).and(field("valid_to", OffsetDateTime.class).gt(at)).orderBy(field("priority", Integer.class).asc()).fetch(this::map); }
    @Override @Transactional public Optional<Promotion> update(Promotion p, Long expectedVersion) {
        int n = dsl.update(PROMOTIONS).set(field("name", String.class), p.name()).set(field("priority", Integer.class), p.priority()).set(field("valid_from", OffsetDateTime.class), p.validFrom()).set(field("valid_to", OffsetDateTime.class), p.validTo()).set(field("is_exclusive", Boolean.class), p.exclusive()).set(field("is_active", Boolean.class), p.active()).set(field("stacking_mode", String.class), p.stackingMode()).set(field("usage_limit", Long.class), p.usageLimit()).set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now()).set(field("version", Long.class), field("version", Long.class).add(1L)).where(field("organization_id", Long.class).eq(p.organizationId())).and(field("id", Long.class).eq(p.id())).and(field("version", Long.class).eq(expectedVersion)).execute();
        if (n == 0) return Optional.empty(); replaceChildren(p.id(), p.rules(), p.rewards()); return findById(p.organizationId(), p.id());
    }
    private void replaceChildren(Long id, List<Rule> rules, List<Reward> rewards) {
        dsl.deleteFrom(RULES).where(field("promotion_id", Long.class).eq(id)).execute(); dsl.deleteFrom(REWARDS).where(field("promotion_id", Long.class).eq(id)).execute();
        if (rules != null) for (Rule r : rules) dsl.insertInto(RULES).set(field("promotion_id", Long.class), id).set(field("rule_type", String.class), r.ruleType()).set(field("product_id", Long.class), r.productId()).set(field("category_id", Long.class), r.categoryId()).set(field("brand_id", Long.class), r.brandId()).set(field("min_qty", BigDecimal.class), r.minQty()).set(field("min_amount", BigDecimal.class), r.minAmount()).set(field("rule_json", JSONB.class), json(r.ruleJson())).set(field("created_at", OffsetDateTime.class), OffsetDateTime.now()).execute();
        if (rewards != null) for (Reward r : rewards) dsl.insertInto(REWARDS).set(field("promotion_id", Long.class), id).set(field("reward_type", String.class), r.rewardType()).set(field("product_id", Long.class), r.productId()).set(field("discount_percent", BigDecimal.class), r.discountPercent()).set(field("discount_amount", BigDecimal.class), r.discountAmount()).set(field("free_qty", BigDecimal.class), r.freeQty()).set(field("reward_json", JSONB.class), json(r.rewardJson())).set(field("created_at", OffsetDateTime.class), OffsetDateTime.now()).execute();
    }
    private JSONB json(String s) { return s == null ? null : JSONB.valueOf(s); }
    private Promotion map(Record r) { Long id = value(r, field("promotions.id", Long.class), field("id", Long.class)); return new Promotion(id, value(r, field("promotions.organization_id", Long.class), field("organization_id", Long.class)), value(r, field("promotions.code", String.class), field("code", String.class)), value(r, field("promotions.name", String.class), field("name", String.class)), value(r, field("promotions.promotion_type", String.class), field("promotion_type", String.class)), value(r, field("promotions.priority", Integer.class), field("priority", Integer.class)), value(r, field("promotions.valid_from", OffsetDateTime.class), field("valid_from", OffsetDateTime.class)), value(r, field("promotions.valid_to", OffsetDateTime.class), field("valid_to", OffsetDateTime.class)), Boolean.TRUE.equals(value(r, field("promotions.is_exclusive", Boolean.class), field("is_exclusive", Boolean.class))), Boolean.TRUE.equals(value(r, field("promotions.is_active", Boolean.class), field("is_active", Boolean.class))), value(r, field("promotions.stacking_mode", String.class), field("stacking_mode", String.class)), value(r, field("promotions.usage_limit", Long.class), field("usage_limit", Long.class)), value(r, field("promotions.redemption_count", Long.class), field("redemption_count", Long.class)), value(r, field("promotions.version", Long.class), field("version", Long.class)), rules(id), rewards(id)); }
    private <T> T value(Record r, Field<T> qualified, Field<T> plain) { T v = r.get(qualified); return v == null ? r.get(plain) : v; }
    private List<Rule> rules(Long id) { return dsl.selectFrom(RULES).where(field("promotion_id", Long.class).eq(id)).orderBy(field("id", Long.class)).fetch(r -> new Rule(r.get(field("id", Long.class)), id, r.get(field("rule_type", String.class)), r.get(field("product_id", Long.class)), r.get(field("category_id", Long.class)), r.get(field("brand_id", Long.class)), r.get(field("min_qty", BigDecimal.class)), r.get(field("min_amount", BigDecimal.class)), value(r.get(field("rule_json", JSONB.class))))); }
    private List<Reward> rewards(Long id) { return dsl.selectFrom(REWARDS).where(field("promotion_id", Long.class).eq(id)).orderBy(field("id", Long.class)).fetch(r -> new Reward(r.get(field("id", Long.class)), id, r.get(field("reward_type", String.class)), r.get(field("product_id", Long.class)), r.get(field("discount_percent", BigDecimal.class)), r.get(field("discount_amount", BigDecimal.class)), r.get(field("free_qty", BigDecimal.class)), value(r.get(field("reward_json", JSONB.class))))); }
    private String value(JSONB j) { return j == null ? null : j.data(); }
}
