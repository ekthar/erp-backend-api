package com.none.erp.payment.infrastructure.persistence.jooq;

import com.none.erp.payment.domain.model.PaymentMethod;
import com.none.erp.payment.domain.repository.PaymentMethodRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.jooq.impl.DSL;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqPaymentMethodRepository implements PaymentMethodRepository {

    private final DSLContext dsl;
    private static final Table<Record> PAYMENT_METHODS = table("payment_methods");

    public JooqPaymentMethodRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    @Transactional
    public PaymentMethod save(PaymentMethod paymentMethod) {
        OffsetDateTime now = OffsetDateTime.now();
        Record record = dsl.insertInto(PAYMENT_METHODS)
                .set(field("organization_id"), paymentMethod.getOrganizationId())
                .set(field("code"), paymentMethod.getCode())
                .set(field("name"), paymentMethod.getName())
                .set(field("method_type"), paymentMethod.getMethodType())
                .set(field("ledger_account_id"), paymentMethod.getLedgerAccountId())
                .set(field("requires_reference"), paymentMethod.getRequiresReference())
                .set(field("is_active"), paymentMethod.getIsActive())
                .set(field("created_at"), now)
                .set(field("updated_at"), now)
                .set(field("created_by"), paymentMethod.getCreatedBy())
                .set(field("updated_by"), paymentMethod.getUpdatedBy())
                .returning(field("id"), field("created_at"), field("updated_at"))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Payment method insert did not return the generated id");
        }

        return new PaymentMethod(
                record.get(field("id"), Long.class),
                paymentMethod.getOrganizationId(),
                paymentMethod.getCode(),
                paymentMethod.getName(),
                paymentMethod.getMethodType(),
                paymentMethod.getLedgerAccountId(),
                paymentMethod.getRequiresReference(),
                paymentMethod.getIsActive(),
                record.get(field("created_at"), OffsetDateTime.class),
                record.get(field("updated_at"), OffsetDateTime.class),
                paymentMethod.getCreatedBy(),
                paymentMethod.getUpdatedBy()
        );
    }

    @Override
    public Optional<PaymentMethod> findById(Long id, Long organizationId) {
        Condition condition = field("id").eq(id);
        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        return dsl.selectFrom(PAYMENT_METHODS)
                .where(condition)
                .fetchOptional(this::mapRecordToPaymentMethod);
    }

    @Override
    public Optional<PaymentMethod> findByCode(String code) {
        return dsl.selectFrom(PAYMENT_METHODS)
                .where(field("code").eq(code))
                .fetchOptional(this::mapRecordToPaymentMethod);
    }

    @Override
    public List<PaymentMethod> findAll(Long organizationId, int offset, int limit) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field("organization_id").eq(organizationId));
        }
        return dsl.selectFrom(PAYMENT_METHODS)
                .where(condition)
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToPaymentMethod);
    }

    @Override
    @Transactional
    public void update(Long id, PaymentMethod paymentMethod) {
        dsl.update(PAYMENT_METHODS)
                .set(field("organization_id"), paymentMethod.getOrganizationId())
                .set(field("code"), paymentMethod.getCode())
                .set(field("name"), paymentMethod.getName())
                .set(field("method_type"), paymentMethod.getMethodType())
                .set(field("ledger_account_id"), paymentMethod.getLedgerAccountId())
                .set(field("requires_reference"), paymentMethod.getRequiresReference())
                .set(field("is_active"), paymentMethod.getIsActive())
                .set(field("updated_at"), OffsetDateTime.now())
                .set(field("updated_by"), paymentMethod.getUpdatedBy())
                .where(field("id").eq(id))
                .execute();
    }

    @Override
    @Transactional
    public void deleteById(Long id) {
        dsl.deleteFrom(PAYMENT_METHODS)
                .where(field("id").eq(id))
                .execute();
    }

    @Override
    public boolean existsByCode(String code) {
        return dsl.fetchExists(
                dsl.selectFrom(PAYMENT_METHODS).where(field("code").eq(code))
        );
    }

    @Override
    public long count(Long organizationId) {
        Long count = dsl.selectCount()
                .from(PAYMENT_METHODS)
                .where(JooqConditions.organizationScope(field("organization_id", Long.class), organizationId))
                .fetchOne(0, Long.class);
        return count != null ? count : 0L;
    }

    private PaymentMethod mapRecordToPaymentMethod(Record record) {
        return new PaymentMethod(
                record.get(field("id"), Long.class),
                record.get(field("organization_id"), Long.class),
                record.get(field("code"), String.class),
                record.get(field("name"), String.class),
                record.get(field("method_type"), String.class),
                record.get(field("ledger_account_id"), Long.class),
                record.get(field("requires_reference"), Boolean.class),
                record.get(field("is_active"), Boolean.class),
                record.get(field("created_at"), OffsetDateTime.class),
                record.get(field("updated_at"), OffsetDateTime.class),
                record.get(field("created_by"), Long.class),
                record.get(field("updated_by"), Long.class)
        );
    }
}