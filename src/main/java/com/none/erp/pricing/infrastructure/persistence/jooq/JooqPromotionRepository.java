package com.none.erp.pricing.infrastructure.persistence.jooq;

import com.none.erp.pricing.domain.exception.PricingExceptions;
import com.none.erp.pricing.domain.model.PromotionModels.Promotion;
import com.none.erp.pricing.domain.model.PromotionModels.Reward;
import com.none.erp.pricing.domain.model.PromotionModels.Rule;
import com.none.erp.pricing.domain.repository.PromotionRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.sql.SQLException;

import static org.jooq.impl.DSL.coalesce;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPromotionRepository implements PromotionRepository {

    private static final Table<Record> PROMOTIONS = table("promotions");
    private static final Table<Record> RULES = table("promotion_rules");
    private static final Table<Record> REWARDS = table("promotion_rewards");

    private final DSLContext dsl;

    public JooqPromotionRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean codeExists(Long organizationId, String code, Long excludingId) {
        var condition = field("organization_id", Long.class).eq(organizationId)
                .and(field("code", String.class).eq(code));
        if (excludingId != null) {
            condition = condition.and(field("id", Long.class).ne(excludingId));
        }
        return dsl.fetchExists(selectOne().from(PROMOTIONS).where(condition));
    }

    @Override
    public Promotion create(Promotion promotion) {
        Record record;
        Long currentUserId = CurrentUserContext.getCurrentUserId().orElse(null);
        try {
            record = dsl.insertInto(PROMOTIONS)
                    .set(field("organization_id", Long.class), promotion.organizationId())
                    .set(field("store_id", Long.class), promotion.storeId())
                    .set(field("code", String.class), promotion.code())
                    .set(field("name", String.class), promotion.name())
                    .set(field("promotion_type", String.class), promotion.promotionType())
                    .set(field("priority", Integer.class), promotion.priority())
                    .set(field("valid_from", OffsetDateTime.class), promotion.validFrom())
                    .set(field("valid_to", OffsetDateTime.class), promotion.validTo())
                    .set(field("is_exclusive", Boolean.class), promotion.exclusive())
                    .set(field("is_active", Boolean.class), promotion.active())
                    .set(field("stacking_mode", String.class), promotion.stackingMode())
                    .set(field("usage_limit", Long.class), promotion.usageLimit())
                    .set(field("redemption_count", Long.class), 0L)
                    .set(field("version", Long.class), 0L)
                    .set(field("created_at", OffsetDateTime.class), OffsetDateTime.now())
                    .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                    .set(field("created_by", Long.class), currentUserId)
                    .set(field("updated_by", Long.class), currentUserId)
                    .returning(field("id", Long.class))
                    .fetchOne();
        } catch (DataAccessException ex) {
            if (isUniqueViolation(ex)) throw new PricingExceptions.Conflict("Promotion code already exists: " + promotion.code());
            throw ex;
        }
        if (record == null) {
            throw new IllegalStateException("Promotion was not created");
        }

        Long id = record.get(field("id", Long.class));
        replaceChildren(id, promotion.rules(), promotion.rewards());
        return findById(promotion.organizationId(), id).orElseThrow();
    }

    @Override
    public Optional<Promotion> findById(Long organizationId, Long id) {
        return dsl.select()
                .from(PROMOTIONS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::map);
    }

    @Override
    public List<Promotion> findAll(Long organizationId, int limit, int offset) {
        return dsl.select()
                .from(PROMOTIONS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("priority", Integer.class).asc(), field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::map);
    }

    @Override
    public long count(Long organizationId) {
        Long count = dsl.selectCount()
                .from(PROMOTIONS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0 : count;
    }

    @Override
    public List<Promotion> findActive(Long organizationId, OffsetDateTime at) {
        return findActive(organizationId, null, at);
    }

    @Override
    public List<Promotion> findActive(Long organizationId, Long storeId, OffsetDateTime at) {
        var condition = field("organization_id", Long.class).eq(organizationId)
                .and(field("is_active", Boolean.class).eq(true))
                .and(field("valid_from", OffsetDateTime.class).le(at))
                .and(field("valid_to", OffsetDateTime.class).gt(at));
        if (storeId != null) {
            // Store-level promotions (store_id set) compete alongside org-wide ones (store_id null).
            condition = condition.and(
                    field("store_id", Long.class).isNull()
                            .or(field("store_id", Long.class).eq(storeId)));
        }
        List<Record> records = dsl.select()
                .from(PROMOTIONS)
                .where(condition)
                .orderBy(field("priority", Integer.class).asc())
                .fetch();
        if (records.isEmpty()) {
            return List.of();
        }

        // Batch-load rules and rewards once for all active promotions instead of
        // two queries per promotion (N+1) on every calculate call.
        List<Long> ids = records.stream()
                .map(record -> value(record, field("promotions.id", Long.class), field("id", Long.class)))
                .toList();
        Map<Long, List<Rule>> rulesByPromotion = loadRules(ids);
        Map<Long, List<Reward>> rewardsByPromotion = loadRewards(ids);
        return records.stream()
                .map(record -> mapPromotion(
                        record,
                        rulesByPromotion.getOrDefault(
                                value(record, field("promotions.id", Long.class), field("id", Long.class)),
                                List.of()),
                        rewardsByPromotion.getOrDefault(
                                value(record, field("promotions.id", Long.class), field("id", Long.class)),
                                List.of())))
                .toList();
    }

    @Override
    public Optional<Promotion> update(Promotion promotion, Long expectedVersion) {
        int updated = dsl.update(PROMOTIONS)
                .set(field("store_id", Long.class), promotion.storeId())
                .set(field("name", String.class), promotion.name())
                .set(field("priority", Integer.class), promotion.priority())
                .set(field("valid_from", OffsetDateTime.class), promotion.validFrom())
                .set(field("valid_to", OffsetDateTime.class), promotion.validTo())
                .set(field("is_exclusive", Boolean.class), promotion.exclusive())
                .set(field("is_active", Boolean.class), promotion.active())
                .set(field("stacking_mode", String.class), promotion.stackingMode())
                .set(field("usage_limit", Long.class), promotion.usageLimit())
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("organization_id", Long.class).eq(promotion.organizationId()))
                .and(field("id", Long.class).eq(promotion.id()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        if (updated == 0) {
            return Optional.empty();
        }

        replaceChildren(promotion.id(), promotion.rules(), promotion.rewards());
        return findById(promotion.organizationId(), promotion.id());
    }

    @Override
    public boolean reserveRedemption(Long organizationId, Long promotionId) {
        Field<Long> usageLimit = field("usage_limit", Long.class);
        Field<Long> redemptionCount = field("redemption_count", Long.class);
        int updated = dsl.update(PROMOTIONS)
                .set(redemptionCount, coalesce(redemptionCount, 0L).add(1L))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("id", Long.class).eq(promotionId))
                .and(usageLimit.isNull().or(redemptionCount.lt(usageLimit)))
                .execute();
        return updated == 1;
    }

    private void replaceChildren(Long promotionId, List<Rule> rules, List<Reward> rewards) {
        dsl.deleteFrom(RULES)
                .where(field("promotion_id", Long.class).eq(promotionId))
                .execute();
        dsl.deleteFrom(REWARDS)
                .where(field("promotion_id", Long.class).eq(promotionId))
                .execute();

        if (rules != null) {
            for (Rule rule : rules) {
                dsl.insertInto(RULES)
                        .set(field("promotion_id", Long.class), promotionId)
                        .set(field("rule_type", String.class), rule.ruleType())
                        .set(field("product_id", Long.class), rule.productId())
                        .set(field("category_id", Long.class), rule.categoryId())
                        .set(field("brand_id", Long.class), rule.brandId())
                        .set(field("min_qty", BigDecimal.class), rule.minQty())
                        .set(field("min_amount", BigDecimal.class), rule.minAmount())
                        .set(field("rule_json", JSONB.class), jsonValue(rule.ruleJson()))
                        .set(field("created_at", OffsetDateTime.class), OffsetDateTime.now())
                        .execute();
            }
        }
        if (rewards != null) {
            for (Reward reward : rewards) {
                dsl.insertInto(REWARDS)
                        .set(field("promotion_id", Long.class), promotionId)
                        .set(field("reward_type", String.class), reward.rewardType())
                        .set(field("product_id", Long.class), reward.productId())
                        .set(field("discount_percent", BigDecimal.class), reward.discountPercent())
                        .set(field("discount_amount", BigDecimal.class), reward.discountAmount())
                        .set(field("free_qty", BigDecimal.class), reward.freeQty())
                        .set(field("reward_json", JSONB.class), jsonValue(reward.rewardJson()))
                        .set(field("created_at", OffsetDateTime.class), OffsetDateTime.now())
                        .execute();
            }
        }
    }

    private JSONB jsonValue(String value) {
        return value == null ? null : JSONB.valueOf(value);
    }

    private String jsonData(JSONB value) {
        return value == null ? null : value.data();
    }

    private Promotion map(Record record) {
        Long id = value(record, field("promotions.id", Long.class), field("id", Long.class));
        return mapPromotion(record, loadRules(List.of(id)).getOrDefault(id, List.of()), loadRewards(List.of(id)).getOrDefault(id, List.of()));
    }

    private Promotion mapPromotion(Record record, List<Rule> rules, List<Reward> rewards) {
        Long id = value(record, field("promotions.id", Long.class), field("id", Long.class));
        return new Promotion(
                id,
                value(record, field("promotions.organization_id", Long.class), field("organization_id", Long.class)),
                value(record, field("promotions.store_id", Long.class), field("store_id", Long.class)),
                value(record, field("promotions.code", String.class), field("code", String.class)),
                value(record, field("promotions.name", String.class), field("name", String.class)),
                value(record, field("promotions.promotion_type", String.class), field("promotion_type", String.class)),
                value(record, field("promotions.priority", Integer.class), field("priority", Integer.class)),
                value(record, field("promotions.valid_from", OffsetDateTime.class), field("valid_from", OffsetDateTime.class)),
                value(record, field("promotions.valid_to", OffsetDateTime.class), field("valid_to", OffsetDateTime.class)),
                Boolean.TRUE.equals(value(record, field("promotions.is_exclusive", Boolean.class), field("is_exclusive", Boolean.class))),
                Boolean.TRUE.equals(value(record, field("promotions.is_active", Boolean.class), field("is_active", Boolean.class))),
                value(record, field("promotions.stacking_mode", String.class), field("stacking_mode", String.class)),
                value(record, field("promotions.usage_limit", Long.class), field("usage_limit", Long.class)),
                value(record, field("promotions.redemption_count", Long.class), field("redemption_count", Long.class)),
                value(record, field("promotions.version", Long.class), field("version", Long.class)),
                rules,
                rewards);
    }

    private Map<Long, List<Rule>> loadRules(List<Long> promotionIds) {
        Map<Long, List<Rule>> rulesByPromotion = new HashMap<>();
        dsl.selectFrom(RULES)
                .where(field("promotion_id", Long.class).in(promotionIds))
                .orderBy(field("id", Long.class))
                .fetch(record -> rulesByPromotion
                        .computeIfAbsent(record.get(field("promotion_id", Long.class)), key -> new java.util.ArrayList<>())
                        .add(mapRule(record)));
        return rulesByPromotion;
    }

    private Map<Long, List<Reward>> loadRewards(List<Long> promotionIds) {
        Map<Long, List<Reward>> rewardsByPromotion = new HashMap<>();
        dsl.selectFrom(REWARDS)
                .where(field("promotion_id", Long.class).in(promotionIds))
                .orderBy(field("id", Long.class))
                .fetch(record -> rewardsByPromotion
                        .computeIfAbsent(record.get(field("promotion_id", Long.class)), key -> new java.util.ArrayList<>())
                        .add(mapReward(record)));
        return rewardsByPromotion;
    }

    private <T> T value(Record record, Field<T> qualified, Field<T> plain) {
        // NOTE: `select *` rows carry unqualified field names ("id", not "promotions.id"), and
        // record.get(qualified) throws "Field ... is not contained in row type" (HTTP 500).
        // Prefer the qualified field only when the row actually contains it.
        if (record.field(qualified) != null) {
            T qualifiedValue = record.get(qualified);
            if (qualifiedValue != null) {
                return qualifiedValue;
            }
        }
        return record.get(plain);
    }

    private Rule mapRule(Record record) {
        Long promotionId = record.get(field("promotion_id", Long.class));
        return new Rule(
                record.get(field("id", Long.class)),
                promotionId,
                record.get(field("rule_type", String.class)),
                record.get(field("product_id", Long.class)),
                record.get(field("category_id", Long.class)),
                record.get(field("brand_id", Long.class)),
                record.get(field("min_qty", BigDecimal.class)),
                record.get(field("min_amount", BigDecimal.class)),
                jsonData(record.get(field("rule_json", JSONB.class))));
    }

    private Reward mapReward(Record record) {
        Long promotionId = record.get(field("promotion_id", Long.class));
        return new Reward(
                record.get(field("id", Long.class)),
                promotionId,
                record.get(field("reward_type", String.class)),
                record.get(field("product_id", Long.class)),
                record.get(field("discount_percent", BigDecimal.class)),
                record.get(field("discount_amount", BigDecimal.class)),
                record.get(field("free_qty", BigDecimal.class)),
                jsonData(record.get(field("reward_json", JSONB.class))));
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
}
