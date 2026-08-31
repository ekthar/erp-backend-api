package com.none.erp.register.infrastructure.persistence.jooq;

import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.register.domain.model.Register;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.model.RegisterSession.UserSummary;
import com.none.erp.register.domain.model.RegisterSessionStatus;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.SelectOnConditionStep;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqRegisterSessionRepository implements RegisterSessionRepository {

    private final DSLContext dsl;
    private final DataScopeEvaluator dataScopeEvaluator;

    public JooqRegisterSessionRepository(DSLContext dsl, DataScopeEvaluator dataScopeEvaluator) {
        this.dsl = dsl;
        this.dataScopeEvaluator = dataScopeEvaluator;
    }

    @Override
    public Optional<RegisterSession> findByIdAndStoreId(Long id, Long storeId) {
        return buildBaseQuery()
                .where(field("rs.id", Long.class).eq(id))
                .and(field("r.store_id", Long.class).eq(storeId))
                .fetchOptional()
                .map(this::mapRecordToSession);
    }

    @Override
    public ResponseDto.PageResult<RegisterSession> findAllByStoreId(Long organizationId, Long storeId, String search, int limit, int offset, DataScopeType evaluatedScope) {
        Condition condition = dataScopeEvaluator.buildCondition(
                DSL.field("r.organization_id", Long.class),
                DSL.field("r.store_id", Long.class),
                DSL.field("rs.created_by", Long.class),
                null,
                evaluatedScope
        );
        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("rs.status", String.class).likeIgnoreCase(searchPattern)
                            .or(field("r.name", String.class).likeIgnoreCase(searchPattern))
            );
        }
        List<RegisterSession> content = buildBaseQuery()
                .where(condition)
                .orderBy(field("rs.id", Long.class).desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToSession);

        long totalElements = dsl.fetchCount(
                buildBaseQuery().where(condition)
        );

        return new ResponseDto.PageResult<>(content, totalElements);
    }

    @Override
    public long countByStoreId(Long storeId) {
        Long count = dsl.selectCount()
                .from(table("register_sessions").as("rs"))
                .join(table("registers").as("r")).on(field("r.id", Long.class).eq(field("rs.register_id", Long.class)))
                .where(field("r.store_id", Long.class).eq(storeId))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    @Override
    public RegisterSession save(RegisterSession session) {
        if (session.getId() == null) {
            Record result = dsl.insertInto(table("register_sessions"))
                    .set(field("register_id", Long.class), session.getRegisterId())
                    .set(field("opened_by", Long.class), session.getOpenedBy())
                    .set(field("closed_by", Long.class), session.getClosedBy())
                    .set(field("opened_at", OffsetDateTime.class), session.getOpenedAt())
                    .set(field("closed_at", OffsetDateTime.class), session.getClosedAt())
                    .set(field("opening_cash", BigDecimal.class), session.getOpeningCash())
                    .set(field("expected_cash", BigDecimal.class), session.getExpectedCash())
                    .set(field("closing_cash", BigDecimal.class), session.getClosingCash())
                    .set(field("variance", BigDecimal.class), session.getVariance())
                    .set(field("status", String.class), session.getStatus())
                    .set(field("business_date", LocalDate.class), session.getBusinessDate()) // Fixes business_date binding
                    .set(field("created_at", OffsetDateTime.class), session.getCreatedAt())
                    .set(field("updated_at", OffsetDateTime.class), session.getUpdatedAt())
                    .returning(field("id", Long.class))
                    .fetchOne();

            if (result == null || result.get("id", Long.class) == null) {
                throw new IllegalStateException("Failed to insert register session.");
            }

            Long generatedId = result.get("id", Long.class);
            return findByIdAndStoreId(generatedId, session.getRegister().getStoreId())
                    .orElseThrow(() -> new IllegalStateException("Failed to retrieve created register session."));
        } else {
            int rowsUpdated = dsl.update(table("register_sessions"))
                    .set(field("closed_by"), session.getClosedBy())
                    .set(field("closed_at"), session.getClosedAt())
                    .set(field("expected_cash"), session.getExpectedCash())
                    .set(field("closing_cash"), session.getClosingCash())
                    .set(field("variance"), session.getVariance())
                    .set(field("status"), session.getStatus())
                    .set(field("updated_at"), session.getUpdatedAt())
                    .where(field("id", Long.class).eq(session.getId()))
                    .execute();

            if (rowsUpdated == 0) {
                throw new IllegalArgumentException("Session update failed for ID: " + session.getId());
            }
            return session;
        }
    }

    private SelectOnConditionStep<Record> buildBaseQuery() {
        return dsl.select(
                        // Session fields
                        field("rs.id", Long.class).as("rs_id"),
                        field("rs.register_id", Long.class).as("rs_register_id"),
                        field("rs.opened_by", Long.class).as("rs_opened_by"),
                        field("rs.closed_by", Long.class).as("rs_closed_by"),
                        field("rs.opened_at", OffsetDateTime.class).as("rs_opened_at"),
                        field("rs.closed_at", OffsetDateTime.class).as("rs_closed_at"),
                        field("rs.opening_cash", BigDecimal.class).as("rs_opening_cash"),
                        field("rs.expected_cash", BigDecimal.class).as("rs_expected_cash"),
                        field("rs.closing_cash", BigDecimal.class).as("rs_closing_cash"),
                        field("rs.variance", BigDecimal.class).as("rs_variance"),
                        field("rs.status", String.class).as("rs_status"),
                        field("rs.business_date", LocalDate.class).as("rs_business_date"),
                        field("rs.created_at", OffsetDateTime.class).as("rs_created_at"),
                        field("rs.updated_at", OffsetDateTime.class).as("rs_updated_at"),

                        // Register fields
                        field("r.organization_id", String.class).as("r_organization_id"),
                        field("r.code", String.class).as("r_code"),
                        field("r.name", String.class).as("r_name"),
                        field("r.store_id", Long.class).as("r_store_id"),
                        field("r.warehouse_id", Long.class).as("r_warehouse_id"),
                        field("r.cash_account_id", Long.class).as("r_cash_account_id"),
                        field("r.default_price_list_id", Long.class).as("r_default_price_list_id"),
                        field("r.device_id", String.class).as("r_device_id"),
                        field("r.is_active", Boolean.class).as("r_is_active"),
                        field("r.created_by", Long.class).as("r_created_by"),
                        field("r.updated_by", Long.class).as("r_updated_by"),
                        field("r.created_at", OffsetDateTime.class).as("r_created_at"),
                        field("r.updated_at", OffsetDateTime.class).as("r_updated_at"),

                        // Opened By User fields
                        field("u1.id", Long.class).as("u1_id"),
                        field("u1.username", String.class).as("u1_name"),
                        field("u1.email", String.class).as("u1_email"),

                        // Closed By User fields
                        field("u2.id", Long.class).as("u2_id"),
                        field("u2.username", String.class).as("u2_name"),
                        field("u2.email", String.class).as("u2_email")
                )
                .from(table("register_sessions").as("rs"))
                .join(table("registers").as("r")).on(field("r.id", Long.class).eq(field("rs.register_id", Long.class)))
                .leftJoin(table("users").as("u1")).on(field("u1.id", Long.class).eq(field("rs.opened_by", Long.class)))
                .leftJoin(table("users").as("u2")).on(field("u2.id", Long.class).eq(field("rs.closed_by", Long.class)));
    }

    private RegisterSession mapRecordToSession(Record r) {
        Register register = new Register(
                r.get("rs_register_id", Long.class),
                r.get("r_organization_id", Long.class),
                r.get("r_store_id", Long.class),
                null,
                r.get("r_code", String.class),
                r.get("r_name", String.class),
                r.get("r_warehouse_id", Long.class),
                r.get("r_cash_account_id", Long.class),
                r.get("r_default_price_list_id", Long.class),
                r.get("r_device_id", String.class),
                r.get("r_is_active", Boolean.class),
                r.get("r_created_by", Long.class),
                r.get("r_updated_by", Long.class),
                r.get("r_created_at", OffsetDateTime.class),
                r.get("r_updated_at", OffsetDateTime.class)
        );

        UserSummary openedByUser = r.get("u1_id", Long.class) != null ?
                new UserSummary(r.get("u1_id", Long.class), r.get("u1_name", String.class), r.get("u1_email", String.class)) : null;

        UserSummary closedByUser = r.get("u2_id", Long.class) != null ?
                new UserSummary(r.get("u2_id", Long.class), r.get("u2_name", String.class), r.get("u2_email", String.class)) : null;

        return new RegisterSession(
                r.get("rs_id", Long.class),
                r.get("rs_register_id", Long.class),
                register,
                r.get("rs_opened_by", Long.class),
                openedByUser,
                r.get("rs_closed_by", Long.class),
                closedByUser,
                r.get("rs_opened_at", OffsetDateTime.class),
                r.get("rs_closed_at", OffsetDateTime.class),
                r.get("rs_opening_cash", BigDecimal.class),
                r.get("rs_expected_cash", BigDecimal.class),
                r.get("rs_closing_cash", BigDecimal.class),
                r.get("rs_variance", BigDecimal.class),
                r.get("rs_status", String.class),
                r.get("rs_business_date", LocalDate.class),
                r.get("rs_created_at", OffsetDateTime.class),
                r.get("rs_updated_at", OffsetDateTime.class)
        );
    }

    public Long sessionExists(Long registerId, Long storeId) {
        Long count = dsl.selectCount()
                .from(table("register_sessions").as("rs"))
                .join(table("registers").as("r")).on(field("r.id", Long.class).eq(field("rs.register_id", Long.class)))
                .where(field("r.store_id", Long.class).eq(storeId))
                .and(field("rs.register_id", Long.class).eq(registerId))
                .and(field("rs.status", String.class).eq(RegisterSessionStatus.OPEN.code()))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    public Long findByOpenedUser(Long openedById, Long storeId, Long organizationId) {
        Condition condition = field("r.store_id").eq(storeId);
        if (organizationId != null) {
            condition = condition.and(field("r.organization_id").eq(organizationId));
        }
        condition = condition.and(field("rs.status", String.class).eq(RegisterSessionStatus.OPEN.code()));
        condition = condition.and(field("rs.opened_by", Long.class).eq(openedById));

        Long count = dsl.selectCount()
                .from(table("register_sessions").as("rs"))
                .join(table("registers").as("r")).on(field("r.id", Long.class).eq(field("rs.register_id", Long.class)))
                .where(condition)
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }
}
