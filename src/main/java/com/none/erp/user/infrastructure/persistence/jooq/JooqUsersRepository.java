package com.none.erp.user.infrastructure.persistence.jooq;

import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import com.none.erp.user.domain.model.User;
import com.none.erp.user.domain.repository.UserRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqUsersRepository implements UserRepository {

    private final DSLContext dsl;
    private final DataScopeEvaluator dataScopeEvaluator;

    public JooqUsersRepository(DSLContext dsl, DataScopeEvaluator dataScopeEvaluator) {
        this.dsl = dsl;
        this.dataScopeEvaluator = dataScopeEvaluator;
    }

    @Override
    public Optional<User> findByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        return dsl.selectFrom(table("users"))
                .where(condition)
                .fetchOptional()
                .map(this::mapRecordToUser);
    }

    @Override
    public Optional<User> findByUsernameAndOrganizationId(String username, Long organizationId) {
        return dsl.selectFrom(table("users"))
                .where(field("username", String.class).eq(username))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(this::mapRecordToUser);
    }

    @Override
    public Optional<User> findByEmailAndOrganizationId(String email, Long organizationId) {
        return dsl.selectFrom(table("users"))
                .where(DSL.lower(field("email", String.class)).eq(email.toLowerCase(Locale.ROOT)))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(this::mapRecordToUser);
    }

    @Override
    public ResponseDto.PageResult<User> findAllByOrganizationId(Long organizationId, String search, int limit, int offset, DataScopeType evaluatedScope) {
        Condition condition = this.dataScopeEvaluator.buildCondition(
                DSL.field("organization_id", Long.class),
                null,
                null,
                null,
                evaluatedScope
        );
        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("username", String.class).likeIgnoreCase(searchPattern)
                    .or(field("email", String.class).likeIgnoreCase(searchPattern))
                    .or(field("phone_number", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<User> content = dsl.selectFrom(table("users"))
                .where(condition)
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToUser);

        long totalElements = dsl.fetchCount(
                dsl.select(field("id")).from(table("users")).where(condition)
        );

        return new ResponseDto.PageResult<>(content, totalElements);
    }

    @Override
    public long countByOrganizationId(Long organizationId) {
        Long count = dsl.selectCount()
                .from(table("users"))
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public boolean existsByUsernameAndOrganizationId(String username, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("users"))
                        .where(field("username", String.class).eq(username))
                        .and(field("organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public boolean existsByEmailAndOrganizationId(String email, Long organizationId) {
        return dsl.fetchExists(
                dsl.selectFrom(table("users"))
                        .where(DSL.lower(field("email", String.class)).eq(email.toLowerCase(Locale.ROOT)))
                        .and(field("organization_id", Long.class).eq(organizationId))
        );
    }

    @Override
    public User save(User user) {
        if (user.getId() == null) {
            Record resultRecord = dsl.insertInto(table("users"))
                    .set(field("organization_id", Long.class), user.getOrganizationId())
                    .set(field("username", String.class), user.getUsername())
                    .set(field("email", String.class), user.getEmail())
                    .set(field("phone_number", String.class), user.getPhoneNumber())
                    .set(field("password_hash", String.class), user.getPasswordHash())
                    .set(field("display_name", String.class), user.getDisplayName())
                    .set(field("is_active", Boolean.class), user.isActive())
                    .set(field("created_at", OffsetDateTime.class), user.getCreatedAt())
                    .set(field("updated_at", OffsetDateTime.class), user.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (resultRecord == null || resultRecord.get("id", Long.class) == null) {
                throw new IllegalStateException("Failed to insert user record into database.");
            }

            Long generatedId = resultRecord.get("id", Long.class);

            return new User(
                    generatedId,
                    user.getOrganizationId(),
                    user.getUsername(),
                    user.getEmail(),
                    user.getPhoneNumber(),
                    user.getPasswordHash(),
                    user.getDisplayName(),
                    user.isActive(),
                    user.getCreatedAt(),
                    user.getUpdatedAt()
            );
        } else {
            int rowsUpdated = dsl.update(table("users"))
                    .set(field("email", String.class), user.getEmail())
                    .set(field("phone_number", String.class), user.getPhoneNumber())
                    .set(field("password_hash", String.class), user.getPasswordHash())
                    .set(field("display_name", String.class), user.getDisplayName())
                    .set(field("is_active", Boolean.class), user.isActive())
                    .set(field("updated_at", OffsetDateTime.class), user.getUpdatedAt())
                    .where(field("id", Long.class).eq(user.getId()))
                    .and(field("organization_id", Long.class).eq(user.getOrganizationId()))
                    .execute();

            if (rowsUpdated == 0) {
                throw new IllegalArgumentException("User update failed. Record not found for ID: " + user.getId());
            }

            return user;
        }
    }

    @Override
    public boolean deleteByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        return dsl.deleteFrom(table("users"))
                .where(condition)
                .execute() > 0;
    }

    private User mapRecordToUser(Record r) {
        return new User(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                r.get("username", String.class),
                r.get("email", String.class),
                r.get("phone_number", String.class),
                r.get("password_hash", String.class),
                r.get("display_name", String.class),
                r.get("is_active", Boolean.class),
                r.get("created_at", OffsetDateTime.class),
                r.get("updated_at", OffsetDateTime.class)
        );
    }
}
