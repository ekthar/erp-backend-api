package com.none.erp.loyalty.infrastructure.persistence.jooq;

import com.none.erp.loyalty.domain.model.LoyaltyAccount;
import com.none.erp.loyalty.domain.model.LoyaltyTransaction;
import com.none.erp.loyalty.domain.repository.LoyaltyRepository;
import com.none.erp.shared.infrastructure.persistence.JooqConditions;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqLoyaltyRepository implements LoyaltyRepository {
    private static final Table<Record> PARTIES = table("parties");
    private static final Table<Record> CUSTOMERS = table("customers");
    private static final Table<Record> ACCOUNTS = table("loyalty_accounts");
    private static final Table<Record> TRANSACTIONS = table("loyalty_transactions");
    private final DSLContext dsl;

    public JooqLoyaltyRepository(DSLContext dsl) { this.dsl = dsl; }

    @Override
    public boolean customerExists(Long organizationId, Long customerId) {
        return dsl.fetchExists(dsl.selectOne().from(PARTIES).join(CUSTOMERS)
                .on(field("parties.id", Long.class).eq(field("customers.party_id", Long.class)))
                .where(field("parties.id", Long.class).eq(customerId))
                .and(JooqConditions.organizationScope(field("parties.organization_id", Long.class), organizationId))
                .and(field("parties.party_type", String.class).eq("CUSTOMER")));
    }

    @Override
    public Optional<LoyaltyAccount> findAccount(Long organizationId, Long customerId) {
        return dsl.select().from(ACCOUNTS).join(CUSTOMERS)
                .on(field("loyalty_accounts.customer_id", Long.class).eq(field("customers.party_id", Long.class)))
                .join(PARTIES).on(field("customers.party_id", Long.class).eq(field("parties.id", Long.class)))
                .where(field("loyalty_accounts.customer_id", Long.class).eq(customerId))
                .and(JooqConditions.organizationScope(field("parties.organization_id", Long.class), organizationId))
                .fetchOptional(this::mapAccount);
    }

    @Override
    public Optional<LoyaltyAccount> findAccountById(Long organizationId, Long accountId) {
        return dsl.select().from(ACCOUNTS).join(CUSTOMERS)
                .on(field("loyalty_accounts.customer_id", Long.class).eq(field("customers.party_id", Long.class)))
                .join(PARTIES).on(field("customers.party_id", Long.class).eq(field("parties.id", Long.class)))
                .where(field("loyalty_accounts.id", Long.class).eq(accountId))
                .and(JooqConditions.organizationScope(field("parties.organization_id", Long.class), organizationId))
                .fetchOptional(this::mapAccount);
    }

    @Override
    public LoyaltyAccount createAccount(LoyaltyAccount account) {
        Record record = dsl.insertInto(ACCOUNTS)
                .set(field("customer_id", Long.class), account.customerId())
                .set(field("account_no", String.class), account.accountNo())
                .set(field("points_balance", BigDecimal.class), account.pointsBalance())
                .set(field("monetary_balance", BigDecimal.class), account.monetaryBalance())
                .set(field("status", String.class), account.status())
                .set(field("created_at", OffsetDateTime.class), account.createdAt())
                .set(field("updated_at", OffsetDateTime.class), account.updatedAt())
                .set(field("version", Long.class), 0L)
                .returning(field("id", Long.class)).fetchOne();
        if (record == null) throw new IllegalStateException("Loyalty account was not created");
        return findAccountByIdForCreate(account.customerId(), record.get(field("id", Long.class)))
                .orElseThrow(() -> new IllegalStateException("Loyalty account was not reloaded"));
    }

    @Override
    public void lockAccount(Long organizationId, Long accountId) {
        dsl.fetch("select pg_advisory_xact_lock(hashtext(?))", "loyalty:" + organizationId + ":" + accountId);
    }

    @Override
    public Optional<LoyaltyAccount> updateBalance(Long organizationId, Long accountId, BigDecimal pointsDelta,
                                                   BigDecimal amountDelta, Long expectedVersion) {
        int updated = dsl.update(ACCOUNTS)
                .set(field("points_balance", BigDecimal.class), field("points_balance", BigDecimal.class).add(pointsDelta))
                .set(field("monetary_balance", BigDecimal.class), field("monetary_balance", BigDecimal.class).add(amountDelta))
                .set(field("updated_at", OffsetDateTime.class), OffsetDateTime.now())
                .set(field("version", Long.class), field("version", Long.class).add(1L))
                .where(field("id", Long.class).eq(accountId))
                .and(field("version", Long.class).eq(expectedVersion))
                .and(field("points_balance", BigDecimal.class).add(pointsDelta).ge(BigDecimal.ZERO))
                .and(field("monetary_balance", BigDecimal.class).add(amountDelta).ge(BigDecimal.ZERO))
                .and(field("id", Long.class).in(dsl.select(field("la.id", Long.class)).from(ACCOUNTS.as("la"))
                        .join(CUSTOMERS.as("c")).on(field("la.customer_id", Long.class).eq(field("c.party_id", Long.class)))
                        .join(PARTIES.as("p")).on(field("c.party_id", Long.class).eq(field("p.id", Long.class)))
                        .where(field("p.organization_id", Long.class).eq(organizationId))))
                .execute();
        return updated == 0 ? Optional.empty() : findAccountById(organizationId, accountId);
    }

    @Override
    public LoyaltyTransaction createTransaction(LoyaltyTransaction transaction) {
        Record record = dsl.insertInto(TRANSACTIONS)
                .set(field("loyalty_account_id", Long.class), transaction.accountId())
                .set(field("sale_id", Long.class), transaction.saleId())
                .set(field("transaction_type", String.class), transaction.transactionType())
                .set(field("points", BigDecimal.class), transaction.points())
                .set(field("amount", BigDecimal.class), transaction.amount())
                .set(field("reference_no", String.class), transaction.referenceNo())
                .set(field("idempotency_key", String.class), transaction.idempotencyKey())
                .set(field("created_at", OffsetDateTime.class), transaction.createdAt())
                .returning(field("id", Long.class)).fetchOne();
        if (record == null) throw new IllegalStateException("Loyalty transaction was not created");
        return new LoyaltyTransaction(record.get(field("id", Long.class)), transaction.accountId(), transaction.saleId(),
                transaction.transactionType(), transaction.points(), transaction.amount(), transaction.referenceNo(),
                transaction.createdAt(), transaction.idempotencyKey());
    }

    @Override
    public Optional<LoyaltyTransaction> findTransactionByIdempotencyKey(Long organizationId, Long accountId,
                                                                        String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            return Optional.empty();
        }
        return dsl.select().from(TRANSACTIONS).join(ACCOUNTS)
                .on(field("loyalty_transactions.loyalty_account_id", Long.class).eq(field("loyalty_accounts.id", Long.class)))
                .join(CUSTOMERS).on(field("loyalty_accounts.customer_id", Long.class).eq(field("customers.party_id", Long.class)))
                .join(PARTIES).on(field("customers.party_id", Long.class).eq(field("parties.id", Long.class)))
                .where(field("loyalty_transactions.loyalty_account_id", Long.class).eq(accountId))
                .and(field("loyalty_transactions.idempotency_key", String.class).eq(idempotencyKey.trim()))
                .and(JooqConditions.organizationScope(field("parties.organization_id", Long.class), organizationId))
                .fetchOptional(this::mapTransaction);
    }

    @Override
    public List<LoyaltyTransaction> findTransactions(Long organizationId, Long customerId, int limit, int offset) {
        return dsl.select().from(TRANSACTIONS).join(ACCOUNTS)
                .on(field("loyalty_transactions.loyalty_account_id", Long.class).eq(field("loyalty_accounts.id", Long.class)))
                .join(CUSTOMERS).on(field("loyalty_accounts.customer_id", Long.class).eq(field("customers.party_id", Long.class)))
                .join(PARTIES).on(field("customers.party_id", Long.class).eq(field("parties.id", Long.class)))
                .where(field("loyalty_accounts.customer_id", Long.class).eq(customerId))
                .and(JooqConditions.organizationScope(field("parties.organization_id", Long.class), organizationId))
                .orderBy(field("loyalty_transactions.created_at", OffsetDateTime.class).desc(), field("loyalty_transactions.id", Long.class).desc())
                .limit(limit).offset(offset).fetch(this::mapTransaction);
    }

    private Optional<LoyaltyAccount> findAccountByIdForCreate(Long customerId, Long id) {
        return dsl.selectFrom(ACCOUNTS).where(field("id", Long.class).eq(id)).and(field("customer_id", Long.class).eq(customerId)).fetchOptional(this::mapAccount);
    }
    private LoyaltyAccount mapAccount(Record r) { return new LoyaltyAccount(r.get(field("id", Long.class)), r.get(field("customer_id", Long.class)), r.get(field("account_no", String.class)), r.get(field("points_balance", BigDecimal.class)), r.get(field("monetary_balance", BigDecimal.class)), r.get(field("status", String.class)), r.get(field("version", Long.class)), r.get(field("created_at", OffsetDateTime.class)), r.get(field("updated_at", OffsetDateTime.class))); }
    private LoyaltyTransaction mapTransaction(Record r) { return new LoyaltyTransaction(r.get(field("loyalty_transactions.id", Long.class)), r.get(field("loyalty_transactions.loyalty_account_id", Long.class)), r.get(field("loyalty_transactions.sale_id", Long.class)), r.get(field("loyalty_transactions.transaction_type", String.class)), r.get(field("loyalty_transactions.points", BigDecimal.class)), r.get(field("loyalty_transactions.amount", BigDecimal.class)), r.get(field("loyalty_transactions.reference_no", String.class)), r.get(field("loyalty_transactions.created_at", OffsetDateTime.class)), r.get(field("loyalty_transactions.idempotency_key", String.class))); }
}
