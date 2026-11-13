package com.none.erp.auth.infrastructure.persistence.jooq;

import com.none.erp.auth.domain.model.User;
import com.none.erp.auth.domain.repository.UserRepository;
import org.jooq.DSLContext;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqUserRepository implements UserRepository {

    private final DSLContext dsl;

    public JooqUserRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Optional<User> findById(Long id) {
        return dsl.selectFrom(table("users"))
                .where(field("id", Long.class).eq(id))
                .fetchOptional()
                .map(r -> new User(
                        r.get("id", Long.class),
                        r.get("organization_id", Long.class),
                        r.get("username", String.class),
                        r.get("password_hash", String.class),
                        r.get("display_name", String.class),
                        r.get("is_active", Boolean.class),
                        r.get("created_at", OffsetDateTime.class),
                        r.get("updated_at", OffsetDateTime.class),
                        r.get("email", String.class),
                        r.get("phone_number", String.class)
                ));
    }

    @Override
    public Optional<User> findByUsername(String username) {
        return dsl.selectFrom(table("users"))
                .where(field("username", String.class).eq(username))
                .fetchOptional()
                .map(r -> new User(
                        r.get("id", Long.class),
                        r.get("organization_id", Long.class),
                        r.get("username", String.class),
                        r.get("password_hash", String.class),
                        r.get("display_name", String.class),
                        r.get("is_active", Boolean.class),
                        r.get("created_at", OffsetDateTime.class),
                        r.get("updated_at", OffsetDateTime.class),
                        r.get("email", String.class),
                        r.get("phone_number", String.class)
                ));
    }

    @Override
    public Optional<User> findByEmail(String email) {
        return dsl.selectFrom(table("users"))
                .where(DSL.lower(field("email", String.class)).eq(email.toLowerCase(Locale.ROOT)))
                .fetchOptional()
                .map(r -> new User(
                        r.get("id", Long.class),
                        r.get("organization_id", Long.class),
                        r.get("username", String.class),
                        r.get("password_hash", String.class),
                        r.get("display_name", String.class),
                        r.get("is_active", Boolean.class),
                        r.get("created_at", OffsetDateTime.class),
                        r.get("updated_at", OffsetDateTime.class),
                        r.get("email", String.class),
                        r.get("phone_number", String.class)
                ));
    }

    @Override
    public Optional<User> findByPhoneNumber(String phoneNumber) {
        return dsl.selectFrom(table("users"))
                .where(field("phone_number", String.class).eq(phoneNumber))
                .fetchOptional()
                .map(r -> new User(
                        r.get("id", Long.class),
                        r.get("organization_id", Long.class),
                        r.get("username", String.class),
                        r.get("password_hash", String.class),
                        r.get("display_name", String.class),
                        r.get("is_active", Boolean.class),
                        r.get("created_at", OffsetDateTime.class),
                        r.get("updated_at", OffsetDateTime.class),
                        r.get("email", String.class),
                        r.get("phone_number", String.class)
                ));
    }

    @Override
    public List<String> findRoleCodesByUserId(Long userId) {
        return dsl.select(field("r.code", String.class))
                .from(table("roles").as("r"))
                .join(table("user_roles").as("ur")).on(field("r.id").eq(field("ur.role_id")))
                .where(field("ur.user_id", Long.class).eq(userId))
                .fetchInto(String.class);
    }

    @Override
    public User save(User user) {
        if (user.getId() == null) {
            Long generatedId = dsl.insertInto(table("users"))
                    .set(field("organization_id"), user.getOrganizationId())
                    .set(field("username"), user.getUsername())
                    .set(field("password_hash"), user.getPasswordHash())
                    .set(field("display_name"), user.getDisplayName())
                    .set(field("is_active"), user.isActive())
                    .set(field("created_at"), user.getCreatedAt())
                    .set(field("updated_at"), user.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOptional()
                    .orElseThrow(() -> new IllegalStateException("User insert did not return the generated id"))
                    .get("id", Long.class);

            return new User(
                    generatedId,
                    user.getOrganizationId(),
                    user.getUsername(),
                    user.getPasswordHash(),
                    user.getDisplayName(),
                    user.isActive(),
                    user.getCreatedAt(),
                    user.getUpdatedAt(),
                    user.getEmail(),
                    user.getPhoneNumber()
            );
        } else {
            dsl.update(table("users"))
                    .set(field("password_hash"), user.getPasswordHash())
                    .set(field("display_name"), user.getDisplayName())
                    .set(field("is_active"), user.isActive())
                    .set(field("updated_at"), user.getUpdatedAt())
                    .where(field("id", Long.class).eq(user.getId()))
                    .execute();
            return user;
        }
    }
}