package com.none.erp.party.infrastructure.persistence.jooq;

import com.none.erp.party.domain.model.Party;
import com.none.erp.party.domain.repository.PartyRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPartyRepository implements PartyRepository {

    private static final Table<Record> PARTIES = table("parties");

    private final DSLContext dsl;

    public JooqPartyRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean codeExists(Long organizationId, String code, Long excludingId) {
        Condition condition = field("organization_id", Long.class).eq(organizationId)
                .and(field("code", String.class).eq(code));
        if (excludingId != null) {
            condition = condition.and(field("id", Long.class).ne(excludingId));
        }
        return dsl.fetchExists(dsl.selectOne().from(PARTIES).where(condition));
    }

    @Override
    public Party create(Party party) {
        Record record = dsl.insertInto(PARTIES)
                .set(field("organization_id", Long.class), party.getOrganizationId())
                .set(field("party_type", String.class), party.getPartyType())
                .set(field("code", String.class), party.getCode())
                .set(field("legal_name", String.class), party.getLegalName())
                .set(field("display_name", String.class), party.getDisplayName())
                .set(field("tax_number", String.class), party.getTaxNumber())
                .set(field("phone", String.class), party.getPhone())
                .set(field("email", String.class), party.getEmail())
                .set(field("is_active", Boolean.class), party.isActive())
                .set(field("created_at", OffsetDateTime.class), party.getCreatedAt())
                .set(field("updated_at", OffsetDateTime.class), party.getUpdatedAt())
                .set(field("created_by", Long.class), party.getCreatedBy())
                .set(field("updated_by", Long.class), party.getUpdatedBy())
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Party was not created");
        }
        return findById(party.getOrganizationId(), record.get(field("id", Long.class)))
                .orElseThrow(() -> new IllegalStateException("Party was not reloaded"));
    }

    @Override
    public Optional<Party> findById(Long organizationId, Long id) {
        return dsl.selectFrom(PARTIES)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .and(field("id", Long.class).eq(id))
                .fetchOptional(this::mapParty);
    }

    @Override
    public List<Party> findAll(Long organizationId, String partyType, String search, Boolean active,
                               int limit, int offset) {
        return dsl.selectFrom(PARTIES)
                .where(partyCondition(organizationId, partyType, search, active))
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapParty);
    }

    @Override
    public long count(Long organizationId, String partyType, String search, Boolean active) {
        Long count = dsl.selectCount()
                .from(PARTIES)
                .where(partyCondition(organizationId, partyType, search, active))
                .fetchOne(0, Long.class);
        return count == null ? 0L : count;
    }

    @Override
    public Optional<Party> update(Party party) {
        int updated = dsl.update(PARTIES)
                .set(field("legal_name", String.class), party.getLegalName())
                .set(field("display_name", String.class), party.getDisplayName())
                .set(field("tax_number", String.class), party.getTaxNumber())
                .set(field("phone", String.class), party.getPhone())
                .set(field("email", String.class), party.getEmail())
                .set(field("is_active", Boolean.class), party.isActive())
                .set(field("updated_at", OffsetDateTime.class), party.getUpdatedAt())
                .set(field("updated_by", Long.class), party.getUpdatedBy())
                .where(field("id", Long.class).eq(party.getId()))
                .and(field("organization_id", Long.class).eq(party.getOrganizationId()))
                .execute();
        return updated == 0
                ? Optional.empty()
                : findById(party.getOrganizationId(), party.getId());
    }

    @Override
    public Optional<Party> updateStatus(Long organizationId, Long id, boolean active) {
        int updated = dsl.update(PARTIES)
                .set(field("is_active", Boolean.class), active)
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .execute();
        return updated == 0 ? Optional.empty() : findById(organizationId, id);
    }

    private Condition partyCondition(Long organizationId, String partyType, String search, Boolean active) {
        Condition condition = JooqConditions.organizationScope(
                field("organization_id", Long.class), organizationId);
        if (partyType != null && !partyType.isBlank()) {
            condition = condition.and(field("party_type", String.class).eq(partyType.trim()));
        }
        if (active != null) {
            condition = condition.and(field("is_active", Boolean.class).eq(active));
        }
        if (search != null && !search.isBlank()) {
            String pattern = "%" + search.trim()
                    .replace("\\", "\\\\")
                    .replace("%", "\\%")
                    .replace("_", "\\_") + "%";
            condition = condition.and(field("code", String.class).likeIgnoreCase(pattern)
                    .or(field("display_name", String.class).likeIgnoreCase(pattern))
                    .or(field("phone", String.class).likeIgnoreCase(pattern))
                    .or(field("email", String.class).likeIgnoreCase(pattern)));
        }
        return condition;
    }

    private Party mapParty(Record record) {
        return new Party(
                record.get(field("id", Long.class)),
                record.get(field("organization_id", Long.class)),
                record.get(field("party_type", String.class)),
                record.get(field("code", String.class)),
                record.get(field("legal_name", String.class)),
                record.get(field("display_name", String.class)),
                record.get(field("tax_number", String.class)),
                record.get(field("phone", String.class)),
                record.get(field("email", String.class)),
                Boolean.TRUE.equals(record.get(field("is_active", Boolean.class))),
                record.get(field("created_at", OffsetDateTime.class)),
                record.get(field("updated_at", OffsetDateTime.class)),
                record.get(field("created_by", Long.class)),
                record.get(field("updated_by", Long.class)));
    }
}
