package com.none.erp.accounting.infrastructure.persistence.jooq;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.PostingRule;
import com.none.erp.accounting.domain.repository.PostingRuleRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.selectOne;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPostingRuleRepository implements PostingRuleRepository {

    private final DSLContext dsl;

    public JooqPostingRuleRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<PostingRule> findPostingRule(Long id, Long organizationId) {
        Record row = dsl.select().from(table("posting_rules"))
                .where(field("id", Long.class).eq(id))
                .and(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapRule);
    }

    @Override
    public Optional<PostingRule> findPostingRule(Long organizationId, String sourceType, String ruleKey) {
        Record row = dsl.select().from(table("posting_rules"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("source_type", String.class).eq(sourceType))
                .and(field("rule_key", String.class).eq(ruleKey))
                .fetchOne();
        return Optional.ofNullable(row).map(this::mapRule);
    }

    @Override
    public List<PostingRule> listPostingRules(Long organizationId, String sourceType) {
        Condition condition = JooqConditions.organizationScope(field("organization_id", Long.class), organizationId);
        if (sourceType != null) {
            condition = condition.and(field("source_type", String.class).eq(sourceType));
        }
        return dsl.select().from(table("posting_rules"))
                .where(condition)
                .orderBy(field("source_type", String.class).asc(), field("rule_key", String.class).asc())
                .fetch().map(this::mapRule);
    }

    @Override
    public boolean existsPostingRule(Long organizationId, String sourceType, String ruleKey) {
        return dsl.fetchExists(selectOne().from(table("posting_rules"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .and(field("source_type", String.class).eq(sourceType))
                .and(field("rule_key", String.class).eq(ruleKey)));
    }

    @Override
    public PostingRule createPostingRule(PostingRule r) {
        try {
            Record inserted = dsl.insertInto(table("posting_rules"))
                    .set(field("organization_id"), r.getOrganizationId())
                    .set(field("source_type"), r.getSourceType())
                    .set(field("rule_key"), r.getRuleKey())
                    .set(field("account_id"), r.getAccountId())
                    .set(field("is_active"), r.isActive())
                    .set(field("version"), r.getVersion())
                    .set(field("created_at"), r.getCreatedAt())
                    .set(field("updated_at"), r.getUpdatedAt())
                    .set(field("created_by"), r.getCreatedBy())
                    .set(field("updated_by"), r.getUpdatedBy())
                    // returning() on a plain table yields no RETURNING clause (see JooqAccountRepository).
                    .returning(field("id", Long.class)).fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Posting rule insert returned no row");
            }
            return findPostingRule(inserted.get(field("id", Long.class)), r.getOrganizationId())
                    .orElseThrow(() -> new IllegalStateException("Posting rule was not reloaded after insert"));
        } catch (DataAccessException ex) {
            if (JooqAccountingSupport.isUniqueViolation(ex)) {
                throw new AccountingExceptions.AlreadyExists(r.getSourceType() + "/" + r.getRuleKey());
            }
            throw ex;
        }
    }

    @Override
    public Optional<PostingRule> updatePostingRule(PostingRule r, Long expectedVersion) {
        int updated = dsl.update(table("posting_rules"))
                .set(field("account_id"), r.getAccountId())
                .set(field("is_active"), r.isActive())
                .set(field("version"), field("version", Long.class).add(1L))
                .set(field("updated_at"), r.getUpdatedAt())
                .set(field("updated_by"), r.getUpdatedBy())
                .where(field("id", Long.class).eq(r.getId()))
                .and(field("organization_id", Long.class).eq(r.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        return updated == 1 ? findPostingRule(r.getId(), r.getOrganizationId()) : Optional.empty();
    }

    private PostingRule mapRule(Record row) {
        return new PostingRule(row.get("id", Long.class), row.get("organization_id", Long.class),
                row.get("source_type", String.class), row.get("rule_key", String.class),
                row.get("account_id", Long.class), Boolean.TRUE.equals(row.get("is_active", Boolean.class)),
                row.get("version", Long.class), row.get("created_at", OffsetDateTime.class),
                row.get("updated_at", OffsetDateTime.class), row.get("created_by", Long.class),
                row.get("updated_by", Long.class));
    }
}
