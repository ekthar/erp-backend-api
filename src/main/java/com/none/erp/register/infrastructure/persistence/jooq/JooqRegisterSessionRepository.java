package com.none.erp.register.infrastructure.persistence.jooq;

import com.none.erp.payment.domain.enums.PaymentStatus;
import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.sale.domain.model.SaleStatus;
import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.register.domain.model.DayCloseStatus;
import com.none.erp.register.domain.model.Register;
import com.none.erp.register.domain.model.RegisterSession;
import com.none.erp.register.domain.model.RegisterSession.UserSummary;
import com.none.erp.register.domain.model.RegisterSessionDayTotals;
import com.none.erp.register.domain.model.RegisterSessionStatus;
import com.none.erp.register.domain.repository.RegisterSessionRepository;
import com.none.erp.shared.application.dto.ResponseDto;
import com.none.erp.shared.infrastructure.security.DataScopeEvaluator;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SelectOnConditionStep;
import org.jooq.exception.DataAccessException;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.SQLException;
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
            Record result;
            try {
                result = dsl.insertInto(table("register_sessions"))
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
            } catch (DataAccessException exception) {
                // Two sessions opened concurrently for the same register: the partial unique
                // index uk_register_sessions_open surfaces SQLSTATE 23505. Surface the race
                // as the module's standard conflict (IllegalStateException -> 409) instead
                // of a raw database error.
                if (isUniqueViolation(exception)) {
                    throw new IllegalStateException(String.format(
                            "An active session already exists for register ID %d.", session.getRegisterId()));
                }
                throw exception;
            }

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

    @Override
    public BigDecimal sumNetCashMovement(Long sessionId) {
        BigDecimal cashIn = dsl.select(DSL.coalesce(DSL.sum(field("p.amount", BigDecimal.class)), BigDecimal.ZERO))
                .from(table("payments").as("p"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("p.sale_id", Long.class)))
                .join(table("payment_methods").as("pm")).on(field("pm.id", Long.class).eq(field("p.payment_method_id", Long.class)))
                .where(field("s.register_session_id", Long.class).eq(sessionId))
                .and(field("s.status", String.class).ne(SaleStatus.VOIDED.code()))
                .and(DSL.upper(field("pm.method_type", String.class)).eq("CASH"))
                .and(field("p.status", String.class).in(
                        PaymentStatus.COMPLETED.name(),
                        PaymentStatus.PARTIALLY_REFUNDED.name(),
                        PaymentStatus.REFUNDED.name()))
                .fetchOne(0, BigDecimal.class);

        BigDecimal cashOut = dsl.select(DSL.coalesce(DSL.sum(field("rf.amount", BigDecimal.class)), BigDecimal.ZERO))
                .from(table("refunds").as("rf"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("rf.sale_id", Long.class)))
                .join(table("payments").as("p")).on(field("p.id", Long.class).eq(field("rf.payment_id", Long.class)))
                .join(table("payment_methods").as("pm")).on(field("pm.id", Long.class).eq(field("p.payment_method_id", Long.class)))
                .where(field("s.register_session_id", Long.class).eq(sessionId))
                .and(field("s.status", String.class).ne(SaleStatus.VOIDED.code()))
                .and(DSL.upper(field("pm.method_type", String.class)).eq("CASH"))
                .and(field("rf.status", String.class).in(
                        RefundStatus.APPROVED.code(),
                        RefundStatus.PROCESSING.code(),
                        RefundStatus.PROCESSED.code()))
                .fetchOne(0, BigDecimal.class);

        return nvl(cashIn).subtract(nvl(cashOut));
    }

    @Override
    public boolean hasAnyRole(Long userId, Long organizationId, List<String> roleCodes) {
        if (userId == null || roleCodes == null || roleCodes.isEmpty()) {
            return false;
        }
        Condition condition = field("ur.user_id", Long.class).eq(userId)
                .and(field("r.code", String.class).in(roleCodes));
        if (organizationId != null) {
            condition = condition.and(field("r.organization_id", Long.class).eq(organizationId));
        }
        Long count = dsl.selectCount()
                .from(table("user_roles").as("ur"))
                .join(table("roles").as("r")).on(field("r.id", Long.class).eq(field("ur.role_id", Long.class)))
                .where(condition)
                .fetchOne(0, Long.class);
        return count != null && count > 0;
    }

    @Override
    public int markDayCloseVerified(Long sessionId, Long verifiedBy, OffsetDateTime verifiedAt) {
        return dsl.update(table("register_sessions"))
                .set(field("day_close_status"), DayCloseStatus.VERIFIED.code())
                .set(field("day_close_verified_by"), verifiedBy)
                .set(field("day_close_verified_at"), verifiedAt)
                .where(field("id", Long.class).eq(sessionId))
                .and(field("day_close_status", String.class).eq(DayCloseStatus.PENDING_VERIFICATION.code()))
                .execute();
    }

    @Override
    public int postDayCloseVariance(Long sessionId, Long journalId, Long postedToEmployeeId) {
        return dsl.update(table("register_sessions"))
                .set(field("day_close_status"), DayCloseStatus.CLOSED.code())
                .set(field("variance_posted_journal_id"), journalId)
                .set(field("variance_posted_to_employee_id"), postedToEmployeeId)
                .where(field("id", Long.class).eq(sessionId))
                .and(field("day_close_status", String.class).eq(DayCloseStatus.VERIFIED.code()))
                .execute();
    }

    @Override
    public Optional<RegisterSessionDayTotals> findDayTotals(Long sessionId, Long storeId) {
        Field<BigDecimal> cashSale = sessionPaymentsByMethodType(sessionId, "CASH");
        Field<BigDecimal> cardSale = sessionPaymentsByMethodType(sessionId, "CARD", "CREDIT_CARD", "DEBIT_CARD");
        Field<BigDecimal> upi = sessionPaymentsByMethodType(sessionId, "UPI");
        Field<BigDecimal> cashRefund = sessionRefunds(sessionId, true);
        Field<BigDecimal> cardRefund = sessionRefunds(sessionId, false, "CARD", "CREDIT_CARD", "DEBIT_CARD");
        Field<BigDecimal> refundAll = sessionRefunds(sessionId, false);

        Record r = dsl.select(
                        field("rs.shift_name", String.class).as("shift_name"),
                        field("rs.day_close_status", String.class).as("day_close_status"),
                        field("rs.opening_cash", BigDecimal.class).as("opening_cash"),
                        cashSale.as("cash_sale"),
                        cardSale.as("card_sale"),
                        upi.as("upi"),
                        cashRefund.as("cash_refund"),
                        cardRefund.as("card_refund"),
                        couponAmount(sessionId).as("coupon"),
                        redeemAmount(sessionId).as("redeem"),
                        creditAmount(sessionId).as("credit"),
                        salesReturnAmount(sessionId).as("returns"),
                        refundAll.as("refunds")
                )
                .from(table("register_sessions").as("rs"))
                .join(table("registers").as("r")).on(field("r.id", Long.class).eq(field("rs.register_id", Long.class)))
                .where(field("rs.id", Long.class).eq(sessionId))
                .and(field("r.store_id", Long.class).eq(storeId))
                .fetchOne();

        if (r == null) {
            return Optional.empty();
        }

        BigDecimal zero = BigDecimal.ZERO;
        BigDecimal opening = nvl(r.get("opening_cash", BigDecimal.class));
        BigDecimal cashSaleAmount = nvl(r.get("cash_sale", BigDecimal.class));
        BigDecimal cardSaleAmount = nvl(r.get("card_sale", BigDecimal.class));
        BigDecimal upiAmount = nvl(r.get("upi", BigDecimal.class));
        BigDecimal couponAmount = nvl(r.get("coupon", BigDecimal.class));
        BigDecimal redeemAmount = nvl(r.get("redeem", BigDecimal.class));
        BigDecimal creditAmount = nvl(r.get("credit", BigDecimal.class));
        BigDecimal salesReturnAmount = nvl(r.get("returns", BigDecimal.class));
        BigDecimal refundAmount = nvl(r.get("refunds", BigDecimal.class));
        BigDecimal cashRefundAmount = nvl(r.get("cash_refund", BigDecimal.class));
        BigDecimal cardRefundAmount = nvl(r.get("card_refund", BigDecimal.class));

        BigDecimal cardAmount = cardSaleAmount.subtract(cardRefundAmount);
        BigDecimal cashBalance = opening.add(cashSaleAmount).subtract(cashRefundAmount);
        BigDecimal grandTotal = cashSaleAmount.add(cardAmount).add(upiAmount).add(creditAmount)
                .add(couponAmount).add(redeemAmount).subtract(salesReturnAmount).subtract(refundAmount);

        return Optional.of(new RegisterSessionDayTotals(
                r.get("shift_name", String.class),
                r.get("day_close_status", String.class),
                cashSaleAmount,
                cardSaleAmount,
                upiAmount,
                cardAmount,
                couponAmount,
                redeemAmount,
                creditAmount,
                salesReturnAmount,
                zero,
                refundAmount,
                zero,
                zero,
                cashBalance,
                grandTotal));
    }

    /**
     * Scalar sub-select summing completed payments on the session's non-voided sales
     * for the given payment method types (same semantics as {@link #sumNetCashMovement}).
     */
    private Field<BigDecimal> sessionPaymentsByMethodType(Long sessionId, String... methodTypes) {
        return DSL.field(dsl.select(DSL.coalesce(DSL.sum(field("p.amount", BigDecimal.class)), BigDecimal.ZERO))
                .from(table("payments").as("p"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("p.sale_id", Long.class)))
                .join(table("payment_methods").as("pm")).on(field("pm.id", Long.class).eq(field("p.payment_method_id", Long.class)))
                .where(field("s.register_session_id", Long.class).eq(sessionId))
                .and(field("s.status", String.class).ne(SaleStatus.VOIDED.code()))
                .and(DSL.upper(field("pm.method_type", String.class)).in(methodTypes))
                .and(field("p.status", String.class).in(
                        PaymentStatus.COMPLETED.name(),
                        PaymentStatus.PARTIALLY_REFUNDED.name(),
                        PaymentStatus.REFUNDED.name())));
    }

    /**
     * Scalar sub-select summing approved/processing/processed refunds on the session's
     * sales. When {@code cashOnly} is set, only refunds against CASH payments count;
     * otherwise an optional non-empty {@code methodTypes} filters the refund's
     * originating payment method.
     */
    private Field<BigDecimal> sessionRefunds(Long sessionId, boolean cashOnly, String... methodTypes) {
        var step = dsl.select(DSL.coalesce(DSL.sum(field("rf.amount", BigDecimal.class)), BigDecimal.ZERO))
                .from(table("refunds").as("rf"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("rf.sale_id", Long.class)))
                .join(table("payments").as("p")).on(field("p.id", Long.class).eq(field("rf.payment_id", Long.class)))
                .join(table("payment_methods").as("pm")).on(field("pm.id", Long.class).eq(field("p.payment_method_id", Long.class)))
                .where(field("s.register_session_id", Long.class).eq(sessionId))
                .and(field("s.status", String.class).ne(SaleStatus.VOIDED.code()))
                .and(field("rf.status", String.class).in(
                        RefundStatus.APPROVED.code(),
                        RefundStatus.PROCESSING.code(),
                        RefundStatus.PROCESSED.code()));
        step = cashOnly
                ? step.and(DSL.upper(field("pm.method_type", String.class)).eq("CASH"))
                : (methodTypes.length == 0
                        ? step
                        : step.and(DSL.upper(field("pm.method_type", String.class)).in(methodTypes)));
        return DSL.field(step);
    }

    /** Scalar sub-select summing REDEEMED coupon discounts on the session's sales. */
    private Field<BigDecimal> couponAmount(Long sessionId) {
        return DSL.field(dsl.select(DSL.coalesce(DSL.sum(field("cr.discount_amount", BigDecimal.class)), BigDecimal.ZERO))
                .from(table("sale_coupon_redemptions").as("cr"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("cr.sale_id", Long.class)))
                .where(field("s.register_session_id", Long.class).eq(sessionId))
                .and(field("s.status", String.class).ne(SaleStatus.VOIDED.code()))
                .and(field("cr.status", String.class).eq("REDEEMED")));
    }

    /** Scalar sub-select summing loyalty redemption amounts (type REDEEM) on the session's sales. */
    private Field<BigDecimal> redeemAmount(Long sessionId) {
        return DSL.field(dsl.select(DSL.coalesce(DSL.sum(field("lt.amount", BigDecimal.class)), BigDecimal.ZERO))
                .from(table("loyalty_transactions").as("lt"))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("lt.sale_id", Long.class)))
                .where(field("s.register_session_id", Long.class).eq(sessionId))
                .and(field("s.status", String.class).ne(SaleStatus.VOIDED.code()))
                .and(DSL.upper(field("lt.transaction_type", String.class)).eq("REDEEM")));
    }

    /** Scalar sub-select summing non-voided CREDIT-type sale grand totals for the session. */
    private Field<BigDecimal> creditAmount(Long sessionId) {
        return DSL.field(dsl.select(DSL.coalesce(DSL.sum(field("s.grand_total", BigDecimal.class)), BigDecimal.ZERO))
                .from(table("sales").as("s"))
                .where(field("s.register_session_id", Long.class).eq(sessionId))
                .and(field("s.status", String.class).ne(SaleStatus.VOIDED.code()))
                .and(DSL.upper(field("s.sale_type", String.class)).eq("CREDIT")));
    }

    /** Scalar sub-select summing completed sale return line refund amounts for the session. */
    private Field<BigDecimal> salesReturnAmount(Long sessionId) {
        return DSL.field(dsl.select(DSL.coalesce(DSL.sum(field("srl.refund_amount", BigDecimal.class)), BigDecimal.ZERO))
                .from(table("sale_returns").as("sr"))
                .join(table("sale_return_lines").as("srl")).on(field("srl.sale_return_id", Long.class).eq(field("sr.id", Long.class)))
                .join(table("sales").as("s")).on(field("s.id", Long.class).eq(field("sr.sale_id", Long.class)))
                .where(field("s.register_session_id", Long.class).eq(sessionId))
                .and(field("sr.status", String.class).eq("COMPLETED")));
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

    private BigDecimal nvl(BigDecimal value) {
        return value != null ? value : BigDecimal.ZERO;
    }
}
