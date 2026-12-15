package com.none.erp.payment.infrastructure.persistence.jooq;

import com.none.erp.payment.application.dto.PaymentDto.PageResult;
import com.none.erp.payment.domain.enums.PaymentStatus;
import com.none.erp.payment.domain.model.Payment;
import com.none.erp.payment.domain.repository.PaymentRepository;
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
public class JooqPaymentRepository implements PaymentRepository {

    private final DSLContext dsl;
    private static final Table<Record> PAYMENTS = table("payments");

    public JooqPaymentRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Payment save(Payment payment) {
        OffsetDateTime now = OffsetDateTime.now();
        Record record = dsl.insertInto(PAYMENTS)
                .set(field("organization_id"), payment.getOrganizationId())
                .set(field("sale_id"), payment.getSaleId())
                .set(field("payment_method_id"), payment.getPaymentMethodId())
                .set(field("amount"), payment.getAmount())
                .set(field("currency"), payment.getCurrency())
                .set(field("reference_no"), payment.getReferenceNo())
                .set(field("authorization_code"), payment.getAuthorizationCode())
                .set(field("status"), payment.getStatus())
                .set(field("paid_at"), payment.getPaidAt())
                .set(field("received_by"), payment.getReceivedBy())
                .set(field("idempotency_key"), payment.getIdempotencyKey())
                .set(field("version"), payment.getVersion() == null ? 0L : payment.getVersion())
                .set(field("created_at"), now)
                .returning(field("id"), field("created_at"))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Payment insert did not return the generated id");
        }

        return new Payment(
                record.get(field("id"), Long.class),
                payment.getOrganizationId(),
                payment.getSaleId(),
                payment.getPaymentMethodId(),
                payment.getAmount(),
                payment.getCurrency(),
                payment.getReferenceNo(),
                payment.getAuthorizationCode(),
                payment.getStatus(),
                payment.getPaidAt(),
                payment.getReceivedBy(),
                record.get(field("created_at"), OffsetDateTime.class),
                payment.getIdempotencyKey(),
                payment.getVersion() == null ? 0L : payment.getVersion()
        );
    }

    @Override
    public Optional<Payment> findByIdempotencyKey(Long organizationId, String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }
        return dsl.selectFrom(PAYMENTS)
                .where(field("organization_id").eq(organizationId))
                .and(field("idempotency_key").eq(idempotencyKey.trim()))
                .fetchOptional(this::mapRecordToPayment);
    }

    @Override
    public Optional<Payment> findById(Long id) {
        return dsl.selectFrom(PAYMENTS)
                .where(field("id").eq(id))
                .fetchOptional(this::mapRecordToPayment);
    }

    @Override
    public Optional<Payment> findByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        return dsl.selectFrom(PAYMENTS)
                .where(condition)
                .fetchOptional(this::mapRecordToPayment);
    }

    @Override
    public List<Payment> findBySaleIdAndOrganizationId(Long saleId, Long organizationId) {
        Condition condition = field("sale_id").eq(saleId);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        return dsl.selectFrom(PAYMENTS)
                .where(condition)
                .fetch(this::mapRecordToPayment);
    }

    @Override
    public PageResult<Payment> findAllWithSearch(Long organizationId, String search, int offset, int limit) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("reference_no", String.class).likeIgnoreCase(searchPattern)
                            .or(field("authorization_code", String.class).likeIgnoreCase(searchPattern))
                            .or(field("status", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<Payment> content = dsl.selectFrom(PAYMENTS)
                .where(condition)
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToPayment);

        long totalElements = dsl.fetchCount(
                dsl.select(field("id")).from(PAYMENTS).where(condition)
        );

        return new PageResult<>(content, totalElements);
    }

    @Override
    public List<Payment> findAllWithSearchAfter(Long organizationId, String search, Long afterId, int limit) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }

        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field("reference_no", String.class).likeIgnoreCase(searchPattern)
                            .or(field("authorization_code", String.class).likeIgnoreCase(searchPattern))
                            .or(field("status", String.class).likeIgnoreCase(searchPattern))
            );
        }

        condition = condition.and(field("id", Long.class).lt(afterId));

        return dsl.selectFrom(PAYMENTS)
                .where(condition)
                .orderBy(field("id", Long.class).desc())
                .limit(limit)
                .fetch(this::mapRecordToPayment);
    }

    @Override
    public Optional<Payment> update(Long id, Payment payment, Long expectedVersion) {
        int updated = dsl.update(PAYMENTS)
                .set(field("organization_id"), payment.getOrganizationId())
                .set(field("sale_id"), payment.getSaleId())
                .set(field("payment_method_id"), payment.getPaymentMethodId())
                .set(field("amount"), payment.getAmount())
                .set(field("currency"), payment.getCurrency())
                .set(field("reference_no"), payment.getReferenceNo())
                .set(field("authorization_code"), payment.getAuthorizationCode())
                .set(field("status"), payment.getStatus())
                .set(field("paid_at"), payment.getPaidAt())
                .set(field("received_by"), payment.getReceivedBy())
                .set(field("version"), field("version", Long.class).add(1L))
                .where(field("id").eq(id))
                .and(field("organization_id").eq(payment.getOrganizationId()))
                .and(field("version", Long.class).eq(expectedVersion))
                .execute();
        if (updated != 1) {
            return Optional.empty();
        }
        return findByIdAndOrganizationId(id, payment.getOrganizationId());
    }

    @Override
    public void deleteById(Long id) {
        dsl.deleteFrom(PAYMENTS)
                .where(field("id").eq(id))
                .execute();
    }

    private Payment mapRecordToPayment(Record record) {
        return new Payment(
                record.get(field("id"), Long.class),
                record.get(field("organization_id"), Long.class),
                record.get(field("sale_id"), Long.class),
                record.get(field("payment_method_id"), Long.class),
                record.get(field("amount"), BigDecimal.class),
                record.get(field("currency"), String.class),
                record.get(field("reference_no"), String.class),
                record.get(field("authorization_code"), String.class),
                record.get(field("status"), String.class),
                record.get(field("paid_at"), OffsetDateTime.class),
                record.get(field("received_by"), Long.class),
                record.get(field("created_at"), OffsetDateTime.class),
                record.get(field("idempotency_key"), String.class),
                record.get(field("version", Long.class))
        );
    }

    @Override
    public Optional<BigDecimal> findAmountById(Long id) {
        Field<BigDecimal> amountField = DSL.field("amount", BigDecimal.class);
        Field<Long> idField = DSL.field("id", Long.class);

        BigDecimal amount = dsl.select(amountField)
                .from(PAYMENTS)
                .where(idField.eq(id))
                .and(field("status").eq(PaymentStatus.COMPLETED.name()))
                .fetchOne(0, BigDecimal.class);

        return Optional.ofNullable(amount);
    }
    
    public Optional<BigDecimal> findAmountById(Long id, Long organizationId) {
        Field<BigDecimal> amountField = DSL.field("amount", BigDecimal.class);
        Field<Long> idField = DSL.field("id", Long.class);
        BigDecimal amount = dsl.select(amountField)
                .from(PAYMENTS)
                .where(idField.eq(id))
                .and(DSL.field("organization_id", Long.class).eq(organizationId))
                .and(DSL.field("status", String.class).eq(PaymentStatus.COMPLETED.name()))
                .fetchOne(0, BigDecimal.class);
        return Optional.ofNullable(amount);
    }
}
