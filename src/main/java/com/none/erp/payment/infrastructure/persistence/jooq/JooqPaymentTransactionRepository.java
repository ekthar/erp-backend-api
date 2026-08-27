package com.none.erp.payment.infrastructure.persistence.jooq;

import com.none.erp.payment.application.dto.PaymentDto.PageResult;
import com.none.erp.payment.domain.model.PaymentTransaction;
import com.none.erp.payment.domain.repository.PaymentTransactionRepository;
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
public class JooqPaymentTransactionRepository implements PaymentTransactionRepository {

    private final DSLContext dsl;

    private static final Table<Record> TRANSACTIONS = table("payment_transactions");
    private static final Table<Record> PAYMENTS = table("payments");

    public JooqPaymentTransactionRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    @Transactional
    public PaymentTransaction save(PaymentTransaction tx) {
        OffsetDateTime now = OffsetDateTime.now();
        Record record = dsl.insertInto(TRANSACTIONS)
                .set(field("payment_id"), tx.getPaymentId())
                .set(field("provider"), tx.getProvider())
                .set(field("provider_transaction_id"), tx.getProviderTransactionId())
                .set(field("request_id"), tx.getRequestId())
                .set(field("response_code"), tx.getResponseCode())
                .set(field("response_message"), tx.getResponseMessage())
                .set(field("status"), tx.getStatus())
                .set(field("processed_at"), tx.getProcessedAt())
                .set(field("created_at"), now)
                .returning(field("id"), field("created_at"))
                .fetchOne();

        return new PaymentTransaction(
                record.get(field("id"), Long.class),
                tx.getPaymentId(),
                tx.getProvider(),
                tx.getProviderTransactionId(),
                tx.getRequestId(),
                tx.getResponseCode(),
                tx.getResponseMessage(),
                tx.getStatus(),
                tx.getProcessedAt(),
                record.get(field("created_at"), OffsetDateTime.class)
        );
    }

    @Override
    public Optional<PaymentTransaction> findByIdAndOrganizationId(Long id, Long organizationId) {
        Condition condition = field(TRANSACTIONS.getName() + ".id").eq(id);

        if (organizationId != null) {
            condition = condition.and(field(PAYMENTS.getName() + ".organization_id").eq(organizationId));
        }

        return dsl.select(TRANSACTIONS.asterisk())
                .from(TRANSACTIONS)
                .join(PAYMENTS).on(field(TRANSACTIONS.getName() + ".payment_id").eq(field(PAYMENTS.getName() + ".id")))
                .where(condition)
                .fetchOptional(this::mapRecordToTransaction);
    }

    @Override
    public List<PaymentTransaction> findByPaymentIdAndOrganizationId(Long paymentId, Long organizationId) {
        Condition condition = field(TRANSACTIONS.getName() + ".payment_id").eq(paymentId);

        if (organizationId != null) {
            condition = condition.and(field(PAYMENTS.getName() + ".organization_id").eq(organizationId));
        }

        return dsl.select(TRANSACTIONS.asterisk())
                .from(TRANSACTIONS)
                .join(PAYMENTS).on(field(TRANSACTIONS.getName() + ".payment_id").eq(field(PAYMENTS.getName() + ".id")))
                .where(condition)
                .fetch(this::mapRecordToTransaction);
    }

    @Override
    public PageResult<PaymentTransaction> findAllWithSearch(Long organizationId, String search, int offset, int limit) {
        Condition condition = DSL.noCondition();

        if (organizationId != null) {
            condition = condition.and(field(PAYMENTS.getName() + ".organization_id").eq(organizationId));
        }

        if (search != null && !search.trim().isEmpty()) {
            String searchPattern = "%" + search.trim() + "%";
            condition = condition.and(
                    field(TRANSACTIONS.getName() + ".provider", String.class).likeIgnoreCase(searchPattern)
                            .or(field(TRANSACTIONS.getName() + ".provider_transaction_id", String.class).likeIgnoreCase(searchPattern))
                            .or(field(TRANSACTIONS.getName() + ".request_id", String.class).likeIgnoreCase(searchPattern))
                            .or(field(TRANSACTIONS.getName() + ".status", String.class).likeIgnoreCase(searchPattern))
            );
        }

        List<PaymentTransaction> content = dsl.select(TRANSACTIONS.asterisk())
                .from(TRANSACTIONS)
                .join(PAYMENTS).on(field(TRANSACTIONS.getName() + ".payment_id").eq(field(PAYMENTS.getName() + ".id")))
                .where(condition)
                .orderBy(field(TRANSACTIONS.getName() + ".id").desc())
                .limit(limit)
                .offset(offset)
                .fetch(this::mapRecordToTransaction);

        long totalElements = dsl.fetchCount(
                dsl.select(field(TRANSACTIONS.getName() + ".id"))
                        .from(TRANSACTIONS)
                        .join(PAYMENTS).on(field(TRANSACTIONS.getName() + ".payment_id").eq(field(PAYMENTS.getName() + ".id")))
                        .where(condition)
        );

        return new PageResult<>(content, totalElements);
    }

    @Override
    public Optional<PaymentTransaction> findLatestByProviderAndTransactionId(String provider, String transactionId) {
        return dsl.selectFrom(TRANSACTIONS)
                .where(field("provider", String.class).eq(provider))
                .and(field("provider_transaction_id", String.class).eq(transactionId))
                .orderBy(field("id", Long.class).desc())
                .limit(1)
                .fetchOptional(this::mapRecordToTransaction);
    }

    @Override
    public boolean existsByProviderAndTransactionIdAndStatus(String provider, String transactionId, String status) {
        return dsl.fetchExists(
                dsl.selectOne()
                        .from(TRANSACTIONS)
                        .where(field("provider", String.class).eq(provider))
                        .and(field("provider_transaction_id", String.class).eq(transactionId))
                        .and(field("status", String.class).eq(status))
        );
    }

    @Override
    public Optional<PaymentTransaction> findLatestByProviderAndPaymentIdAndStatus(
            String provider, Long paymentId, String status) {
        return dsl.selectFrom(TRANSACTIONS)
                .where(field("provider", String.class).eq(provider))
                .and(field("payment_id", Long.class).eq(paymentId))
                .and(field("status", String.class).eq(status))
                .orderBy(field("id", Long.class).desc())
                .limit(1)
                .fetchOptional(this::mapRecordToTransaction);
    }

    private PaymentTransaction mapRecordToTransaction(Record record) {
        return new PaymentTransaction(
                record.get(field("id"), Long.class),
                record.get(field("payment_id"), Long.class),
                record.get(field("provider"), String.class),
                record.get(field("provider_transaction_id"), String.class),
                record.get(field("request_id"), String.class),
                record.get(field("response_code"), String.class),
                record.get(field("response_message"), String.class),
                record.get(field("status"), String.class),
                record.get(field("processed_at"), OffsetDateTime.class),
                record.get(field("created_at"), OffsetDateTime.class)
        );
    }
}