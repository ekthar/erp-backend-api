package com.none.erp.user.infrastructure.persistence.jooq;

import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Locale;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

/**
 * Provisioning-only jOOQ access for the user-owned users / user_stores tables.
 * Deliberately separate from the CRUD-shaped {@code JooqUsersRepository}: onboarding
 * provisioning needs a globally-unique username check (users.username is unique across
 * organizations, the CRUD port only checks per organization) and a primary-store link
 * (is_primary = true), which {@code JooqUserStoreRepository.assignStoresToUser} does not
 * set.
 */
@Repository
public class JooqUserProvisioningRepository {

    private final DSLContext dsl;

    public JooqUserProvisioningRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    public boolean existsUsername(String username) {
        return dsl.fetchExists(dsl.selectOne()
                .from(table("users"))
                .where(field("username", String.class).eq(username)));
    }

    public boolean existsEmail(String email) {
        return dsl.fetchExists(dsl.selectOne()
                .from(table("users"))
                .where(DSL.lower(field("email", String.class)).eq(email.toLowerCase(Locale.ROOT))));
    }

    public Optional<Long> findPlatformActorId() {
        return Optional.ofNullable(dsl.select(field("id", Long.class))
                .from(table("users"))
                .where(field("username", String.class).eq("superadmin"))
                .fetchOne(field("id", Long.class)));
    }

    public long insertUser(Long organizationId, String username, String email, String passwordHash,
                           String displayName) {
        Record inserted = dsl.insertInto(table("users"))
                .set(field("organization_id"), organizationId)
                .set(field("username"), username)
                .set(field("email"), email)
                .set(field("password_hash"), passwordHash)
                .set(field("display_name"), displayName)
                .set(field("is_active"), true)
                .set(field("created_at"), OffsetDateTime.now())
                .set(field("updated_at"), OffsetDateTime.now())
                .returning(field("id", Long.class))
                .fetchOne();
        return inserted.get(field("id", Long.class));
    }

    public void linkPrimaryStore(Long userId, Long storeId) {
        if (userId == null || storeId == null) {
            return;
        }
        dsl.insertInto(table("user_stores"), field("user_id"), field("store_id"), field("is_primary"))
                .values(userId, storeId, true)
                .onConflictDoNothing()
                .execute();
    }

    public Optional<Long> findPrimaryStoreId(Long userId) {
        return Optional.ofNullable(dsl.select(field("store_id", Long.class))
                .from(table("user_stores"))
                .where(field("user_id", Long.class).eq(userId))
                .and(field("is_primary", Boolean.class).eq(true))
                .fetchOne(field("store_id", Long.class)));
    }
}
