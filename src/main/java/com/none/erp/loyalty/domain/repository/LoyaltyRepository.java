package com.none.erp.loyalty.domain.repository;

import com.none.erp.loyalty.domain.model.LoyaltyAccount;
import com.none.erp.loyalty.domain.model.LoyaltyTransaction;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

public interface LoyaltyRepository {
    boolean customerExists(Long organizationId, Long customerId);
    Optional<LoyaltyAccount> findAccount(Long organizationId, Long customerId);
    Optional<LoyaltyAccount> findAccountById(Long organizationId, Long accountId);
    LoyaltyAccount createAccount(LoyaltyAccount account);
    void lockAccount(Long organizationId, Long accountId);
    Optional<LoyaltyAccount> updateBalance(Long organizationId, Long accountId, BigDecimal pointsDelta,
                                           BigDecimal amountDelta, Long expectedVersion);
    LoyaltyTransaction createTransaction(LoyaltyTransaction transaction);

    /**
     * Idempotency lookup for loyalty adjustments: the prior transaction created with this key
     * for the account (whose owner belongs to the organization), or empty when the key is new.
     */
    Optional<LoyaltyTransaction> findTransactionByIdempotencyKey(Long organizationId, Long accountId,
                                                                 String idempotencyKey);
    List<LoyaltyTransaction> findTransactions(Long organizationId, Long customerId, int limit, int offset);
}
