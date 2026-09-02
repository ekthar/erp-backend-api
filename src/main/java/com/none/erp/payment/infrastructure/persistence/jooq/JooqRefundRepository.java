package com.none.erp.payment.infrastructure.persistence.jooq;

import com.none.erp.payment.application.dto.PaymentDto.PageResult;
import com.none.erp.payment.domain.enums.RefundStatus;
import com.none.erp.payment.domain.model.Refund;
import com.none.erp.payment.domain.repository.RefundRepository;
import org.jooq.*;
import org.jooq.Record;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqRefundRepository implements RefundRepository {

    private final DSLContext dsl;
    private static final Table<Record> REFUNDS = table("refunds");
    private final Field<Long> saleIdField = field("sale_id", Long.class);
    private final Field<Long> paymentIdField = field("payment_id", Long.class);
    private final Field<String> statusField = field("status", String.class);
    /**
     * Statuses that count against the remaining-refundable cap. PENDING_AUTHORIZATION is
     * excluded because it is only a request, while FAILED and REJECTED never moved money.
     */
    private static final List<String> CAP_CONTRIBUTING_STATUSES = List.of(
            RefundStatus.APPROVED.code(),
            RefundStatus.PROCESSING.code(),
            RefundStatus.PROCESSED.code());

    public JooqRefundRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Refund save(Refund refund) {
        Record record = dsl.insertInto(REFUNDS)
                .set(field("organization_id"), refund.getOrganizationId())
                .set(field("sale_id"), refund.getSaleId())
                .set(field("payment_id"), refund.getPaymentId())
                .set(field("refund_no"), refund.getRefundNo())
                .set(field("amount"), refund.getAmount())
                .set(field("reason"), refund.getReason())
                .set(field("status"), refund.getStatus())
                .set(field("refunded_at"), refund.getRefundedAt())
                .returning(field("id"))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Refund insert did not return the generated id");
        }

        return new Refund(
                record.get(field("id"), Long.class),
                refund.getOrganizationId(),
                refund.getSaleId(),
                refund.getPaymentId(),
                refund.getRefundNo(),
                refund.getAmount(),
                refund.getReason(),
                refund.getStatus(),
                refund.getRefundedAt()
        );
    }

    @Override
    public Optional<Refund> findByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        return dsl.selectFrom(REFUNDS)
                .where(condition)
                .fetchOptional(this::mapRecordToRefund);
    }

    @Override
    public List<Refund> findBySaleIdAndOrganizationId(Long saleId, Long organizationId) {
        Condition condition = field("sale_id").eq(saleId);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        return dsl.selectFrom(REFUNDS)
                .where(condition)
                .fetch(this::mapRecordToRefund);
    }

    @Override
    public List<Refund> findByPaymentIdAndOrganizationId(Long paymentId, Long organizationId) {
        Condition condition = field("payment_id").eq(paymentId);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        return dsl.selectFrom(REFUNDS)
                .where(condition)
                .fetch(this::mapRecordToRefund);
    }

    @Override
    public PageResult<Refund> findAllWithSearch(Long organizationId, String search, int offset, int limit) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("refund_no", String.class).likeIgnoreCase(searchPattern)
                            .or(field("reason", String.class).likeIgnoreCase(searchPattern))
                            .or(field("status", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<Refund> content = dsl.selectFrom(REFUNDS)
                .where(condition)
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToRefund);

        long totalElements = dsl.fetchCount(
                dsl.select(field("id")).from(REFUNDS).where(condition)
        );

        return new PageResult<>(content, totalElements);
    }

    @Override
    public void update(Long id, Refund refund) {
        dsl.update(REFUNDS)
                .set(field("organization_id"), refund.getOrganizationId())
                .set(field("sale_id"), refund.getSaleId())
                .set(field("payment_id"), refund.getPaymentId())
                .set(field("refund_no"), refund.getRefundNo())
                .set(field("amount"), refund.getAmount())
                .set(field("reason"), refund.getReason())
                .set(field("status"), refund.getStatus())
                .set(field("refunded_at"), refund.getRefundedAt())
                .where(field("id").eq(id))
                .execute();
    }

    @Override
    public void deleteById(Long id) {
        dsl.deleteFrom(REFUNDS)
                .where(field("id").eq(id))
                .execute();
    }

    private Refund mapRecordToRefund(Record record) {
        return new Refund(
                record.get(field("id"), Long.class),
                record.get(field("organization_id"), Long.class),
                record.get(field("sale_id"), Long.class),
                record.get(field("payment_id"), Long.class),
                record.get(field("refund_no"), String.class),
                record.get(field("amount"), BigDecimal.class),
                record.get(field("reason"), String.class),
                record.get(field("status"), String.class),
                record.get(field("refunded_at"), OffsetDateTime.class)
        );
    }

    @Override
    public Optional<Refund> findById(Long id) {
        return dsl.selectFrom(REFUNDS)
                .where(field("id").eq(id))
                .fetchOptional(this::mapRecordToRefund);
    }

    @Override
    public Optional<BigDecimal> findTotalRefundedAmountBySaleId(Long saleId) {
        Field<BigDecimal> amountField = DSL.field("amount", BigDecimal.class);
        Field<Long> saleIdField = DSL.field("sale_id", Long.class);
        Field<String> statusField = DSL.field("status", String.class);

        BigDecimal total = dsl.select(DSL.coalesce(DSL.sum(amountField), BigDecimal.ZERO))
                .from(REFUNDS)
                .where(saleIdField.eq(saleId))
                .and(statusField.in(CAP_CONTRIBUTING_STATUSES))
                .fetchOne(0, BigDecimal.class);

        return Optional.of(total != null ? total : BigDecimal.ZERO);
    }

    @Override
    public Optional<BigDecimal> findTotalRefundedAmountByPaymentId(Long paymentId) {
        Field<BigDecimal> amountField = DSL.field("amount", BigDecimal.class);
        Field<Long> paymentField = DSL.field("payment_id", Long.class);
        Field<String> statusField = DSL.field("status", String.class);

        BigDecimal total = dsl.select(DSL.coalesce(DSL.sum(amountField), BigDecimal.ZERO))
                .from(REFUNDS)
                .where(paymentIdField.eq(paymentId))
                .and(statusField.in(CAP_CONTRIBUTING_STATUSES))
                .fetchOne(0, BigDecimal.class);

        return Optional.of(total != null ? total : BigDecimal.ZERO);
    }

    @Override
    public boolean existsBySaleIdAndStatusIn(Long saleId, List<String> statuses) {
        if (saleId == null || statuses == null || statuses.isEmpty()) {
            return false;
        }

        return dsl.fetchExists(
                dsl.selectOne()
                        .from(REFUNDS)
                        .where(saleIdField.eq(saleId))
                        .and(statusField.in(statuses))
        );
    }

    @Override
    public boolean existsByPaymentIdAndStatusIn(Long paymentId, List<String> statuses) {
        if (paymentId == null || statuses == null || statuses.isEmpty()) {
            return false;
        }

        return dsl.fetchExists(
                dsl.selectOne()
                        .from(REFUNDS)
                        .where(paymentIdField.eq(paymentId))
                        .and(statusField.in(statuses))
        );
    }

    public Optional<BigDecimal> findTotalRefundedAmountBySaleId(Long saleId, Long organizationId) {
        Field<BigDecimal> amountField = field("amount", BigDecimal.class);
        BigDecimal total = dsl.select(DSL.coalesce(DSL.sum(amountField), BigDecimal.ZERO))
                .from(REFUNDS)
                .where(saleIdField.eq(saleId))
                .and(DSL.field("organization_id", Long.class).eq(organizationId))
                .and(statusField.in(CAP_CONTRIBUTING_STATUSES))
                .fetchOne(0, BigDecimal.class);
        return Optional.of(total != null ? total : BigDecimal.ZERO);
    }

    
    public Optional<BigDecimal> findTotalRefundedAmountByPaymentId(Long paymentId, Long organizationId) {
        Field<BigDecimal> amountField = field("amount", BigDecimal.class);
        BigDecimal total = dsl.select(DSL.coalesce(DSL.sum(amountField), BigDecimal.ZERO))
                .from(REFUNDS)
                .where(paymentIdField.eq(paymentId))
                .and(DSL.field("organization_id", Long.class).eq(organizationId))
                .and(statusField.in(CAP_CONTRIBUTING_STATUSES))
                .fetchOne(0, BigDecimal.class);
        return Optional.of(total != null ? total : BigDecimal.ZERO);
    }

    
    public boolean existsBySaleIdAndStatusIn(Long saleId, List<String> statuses, Long organizationId) {
        if (saleId == null || statuses == null || statuses.isEmpty()) return false;
        return dsl.fetchExists(dsl.selectOne().from(REFUNDS)
                .where(saleIdField.eq(saleId))
                .and(DSL.field("organization_id", Long.class).eq(organizationId))
                .and(statusField.in(statuses)));
    }

    
    public boolean existsByPaymentIdAndStatusIn(Long paymentId, List<String> statuses, Long organizationId) {
        if (paymentId == null || statuses == null || statuses.isEmpty()) return false;
        return dsl.fetchExists(dsl.selectOne().from(REFUNDS)
                .where(paymentIdField.eq(paymentId))
                .and(DSL.field("organization_id", Long.class).eq(organizationId))
                .and(statusField.in(statuses)));
    }

    @Override
    public void lockRefundCapKey(Long organizationId, Long paymentId, Long saleId) {
        String lockKey = organizationId + ":refund-cap:"
                + (paymentId != null ? "payment:" + paymentId : "sale:" + saleId);
        dsl.fetch("SELECT pg_advisory_xact_lock(hashtext(?))", lockKey);
    }

    @Override
    public boolean claimApprovedForProcessing(Long refundId, Long organizationId) {
        return dsl.update(REFUNDS)
                .set(statusField, RefundStatus.PROCESSING.code())
                .where(field("id", Long.class).eq(refundId))
                .and(DSL.field("organization_id", Long.class).eq(organizationId))
                .and(statusField.eq(RefundStatus.APPROVED.code()))
                .execute() == 1;
    }
}
