package com.none.erp.auth.infrastructure.persistence.jooq;

import com.none.erp.auth.domain.repository.RefreshTokenRepository;
import org.jooq.DSLContext;
import org.springframework.stereotype.Repository;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqRefreshTokenRepository implements RefreshTokenRepository {
    private final DSLContext dsl;

    public JooqRefreshTokenRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public void revokeAllForUser(Long userId) {
        dsl.update(table("user_refresh_tokens"))
                .set(field("revoked", Boolean.class), true)
                .where(field("user_id", Long.class).eq(userId))
                .and(field("revoked", Boolean.class).eq(false))
                .execute();
    }
}
