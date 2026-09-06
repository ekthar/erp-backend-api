package com.none.erp.pricing.rules.infrastructure.persistence.jooq;

import com.none.erp.pricing.rules.domain.model.RuleDefinition;
import com.none.erp.pricing.rules.domain.repository.PricingRuleRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.jooq.DSLContext;
import org.jooq.JSONB;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

/**
 * Untyped jOOQ persistence for {@code pricing_rules} (see V566). Mirrors the
 * {@code JooqPromotionRepository} style: untyped table/field references, JSONB
 * round-tripping through {@link JSONB}, organization scoping via
 * {@link JooqConditions#organizationScope}, and optimistic-lock updates that
 * bump {@code version} in the same statement they check it.
 */
@Repository
public class JooqPricingRuleRepository implements PricingRuleRepository {

    private static final Table<Record> PRICING_RULES = table("pricing_rules");

    private final DSLContext dsl;

    public JooqPricingRuleRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public RuleDefinition create(RuleDefinition rule) {
        Long currentUserId = CurrentUserContext.getCurrentUserId().orElse(null);
        OffsetDateTime now = OffsetDateTime.now();
        Record record = dsl.insertInto(PRICING_RULES)
                .set(field("organization_id", Long.class), rule.organizationId())
                .set(field("name", String.class), rule.name())
                .set(field("priority", Integer.class), rule.priority())
                .set(field("status", String.class), rule.status())
                .set(field("start_at", OffsetDateTime.class), rule.startAt())
                .set(field("end_at", OffsetDateTime.class), rule.endAt())
                .set(field("condition_json", JSONB.class), jsonb(rule.conditionJson()))
                .set(field("action_json", JSONB.class), jsonb(rule.actionJson()))
                .set(field("stop_on_match", Boolean.class), rule.stopOnMatch())
                .set(field("version", Long.class), 0L)
                .set(field("created_by", Long.class), rule.createdBy() != null ? rule.createdBy() : currentUserId)
                .set(field("updated_by", Long.class), rule.updatedBy() != null ? rule.updatedBy() : currentUserId)
                .set(field("created_at", OffsetDateTime.class), now)
                .set(field("updated_at", OffsetDateTime.class), now)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Pricing rule was not created");
        }
        return findById(rule.organizationId(), record.get(field("id", Long.class))).orElseThrow();
    }

    @Override
    public Optional<RuleDefinition> findById(Long organizationId, Long id) {
        return dsl.select()
                .from(PRICING_RULES)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::map);
    }

    @Override
    public List<RuleDefinition> findAll(Long organizationId, int limit, int offset) {
        return dsl.select()
                .from(PRICING_RULES)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .orderBy(field("priority", Integer.class).asc(), field("id", Long.class).asc())
                .limit(limit)
                .offset(offset)
                .fetch(this::map);
    }

    @Override
    public long count(Long organizationId) {
        Long count = dsl.selectCount()
                .from(PRICING_RULES)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count == null ? 0 : count;
    }

    @Override
    public Optional<RuleDefinition> update(RuleDefinition rule, Long expectedVersion) {
        var step = dsl.update(PRICING_RULES)
                .set(field("name", String.class), rule.name())
                .set(field("priority", Integer.class), rule.priority())
                .set(field("status", String.class), rule.status())
                .set(field("start_at", OffsetDateTime.class), rule.startAt())
                .set(field("end_at", OffsetDateTime.class), rule.endAt())
                .set(field("condition_json", JSONB.class), jsonb(rule.conditionJson()))
                .set(field("action_json", JSONB.class), jsonb(rule.actionJson()))
                .set(field("stop_on_match", Boolean.class), rule.stopOnMatch())
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), rule.organizationId()))
                .and(field("id", Long.class).eq(rule.id()));
        if (expectedVersion != null) {
            step = step.and(field("version", Long.class).eq(expectedVersion));
        }
        return step.execute() == 0
                ? Optional.empty()
                : findById(rule.organizationId(), rule.id());
    }

    @Override
    public Optional<RuleDefinition> updateStatus(Long organizationId, Long id, String status, Long expectedVersion) {
        var step = dsl.update(PRICING_RULES)
                .set(field("status", String.class), status)
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id));
        if (expectedVersion != null) {
            step = step.and(field("version", Long.class).eq(expectedVersion));
        }
        return step.execute() == 0 ? Optional.empty() : findById(organizationId, id);
    }

    @Override
    public int updatePriority(Long organizationId, Long id, int priority, Long expectedVersion) {
        var step = dsl.update(PRICING_RULES)
                .set(field("priority", Integer.class), priority)
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("updated_by", Long.class), CurrentUserContext.getCurrentUserId().orElse(null))
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id));
        if (expectedVersion != null) {
            step = step.and(field("version", Long.class).eq(expectedVersion));
        }
        return step.execute();
    }

    @Override
    public boolean delete(Long organizationId, Long id) {
        return dsl.deleteFrom(PRICING_RULES)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id))
                .execute() == 1;
    }

    @Override
    public List<RuleDefinition> findCandidates(Long organizationId, OffsetDateTime at) {
        return dsl.select()
                .from(PRICING_RULES)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("status", String.class).eq(RuleDefinition.STATUS_ACTIVE))
                // Inclusive validity window; open-ended on either null bound.
                .and(field("start_at", OffsetDateTime.class).isNull()
                        .or(field("start_at", OffsetDateTime.class).le(at)))
                .and(field("end_at", OffsetDateTime.class).isNull()
                        .or(field("end_at", OffsetDateTime.class).ge(at)))
                .orderBy(field("priority", Integer.class).asc(), field("id", Long.class).asc())
                .fetch(this::map);
    }

    @Override
    public List<RuleDefinition> findByIds(Long organizationId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        return dsl.select()
                .from(PRICING_RULES)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).in(ids))
                .orderBy(field("priority", Integer.class).asc(), field("id", Long.class).asc())
                .fetch(this::map);
    }

    private RuleDefinition map(Record record) {
        return new RuleDefinition(
                record.get(field("id", Long.class)),
                record.get(field("organization_id", Long.class)),
                record.get(field("name", String.class)),
                record.get(field("priority", Integer.class)),
                record.get(field("status", String.class)),
                record.get(field("start_at", OffsetDateTime.class)),
                record.get(field("end_at", OffsetDateTime.class)),
                json(record.get(field("condition_json", JSONB.class))),
                json(record.get(field("action_json", JSONB.class))),
                Boolean.TRUE.equals(record.get(field("stop_on_match", Boolean.class))),
                record.get(field("version", Long.class)),
                record.get(field("created_by", Long.class)),
                record.get(field("updated_by", Long.class)),
                record.get(field("created_at", OffsetDateTime.class)),
                record.get(field("updated_at", OffsetDateTime.class)));
    }

    private JSONB jsonb(String value) {
        return value == null ? null : JSONB.valueOf(value);
    }

    private String json(JSONB value) {
        return value == null ? null : value.data();
    }
}
