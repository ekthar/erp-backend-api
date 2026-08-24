package com.none.erp.user.infrastructure.persistence.jooq;

import com.none.erp.user.domain.repository.UserStoreRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqUserStoreRepository implements UserStoreRepository {

    private final DSLContext dsl;

    // Adjust table and column names to match your generated jOOQ classes
    private static final org.jooq.Table<?> USER_STORE = table("user_stores");
    private static final org.jooq.Field<Long> USER_ID = field("user_id", Long.class);
    private static final org.jooq.Field<Long> STORE_ID = field("store_id", Long.class);
    private static final org.jooq.Field<Boolean> IS_PRIMARY = field("is_primary", Boolean.class);

    public JooqUserStoreRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public boolean hasAccessToStore(Long userId, Long storeId) {
        if (userId == null || storeId == null) {
            return false;
        }
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(USER_STORE)
                        .where(USER_ID.eq(userId))
                        .and(STORE_ID.eq(storeId))
        );
    }

    @Override
    public List<Long> findStoreIdsByUserId(Long userId) {
        if (userId == null) {
            return List.of();
        }
        return dsl.select(STORE_ID)
                .from(USER_STORE)
                .where(USER_ID.eq(userId))
                .fetchInto(Long.class);
    }

    @Override
    @Transactional
    public void assignStoresToUser(Long userId, List<Long> storeIds) {
        if (userId == null || storeIds == null || storeIds.isEmpty()) {
            return;
        }

        // Batch insert assigned store IDs
        var queries = storeIds.stream()
                .distinct()
                .map(storeId -> dsl.insertInto(USER_STORE)
                        .columns(USER_ID, STORE_ID)
                        .values(userId, storeId)
                        .onDuplicateKeyIgnore()) // Handles existing assignments gracefully
                .toList();

        dsl.batch(queries).execute();
    }

    @Override
    @Transactional
    public void removeAllStoresFromUser(Long userId) {
        if (userId == null) {
            return;
        }
        dsl.deleteFrom(USER_STORE)
                .where(USER_ID.eq(userId))
                .execute();
    }

    @Override
    public Optional<Long> findPrimaryStoreByUserId(Long userId) {
        if (userId == null) {
            return Optional.empty();
        }

        return dsl.select(STORE_ID)
                .from(USER_STORE)
                .where(USER_ID.eq(userId))
                .and(IS_PRIMARY.eq(true))
                .fetchOptional(STORE_ID);
    }
}