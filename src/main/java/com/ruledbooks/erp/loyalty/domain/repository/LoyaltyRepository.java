package com.ruledbooks.erp.loyalty.domain.repository;

import com.ruledbooks.erp.loyalty.domain.model.LoyaltyAccount;
import com.ruledbooks.erp.loyalty.domain.model.LoyaltyTransaction;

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
    List<LoyaltyTransaction> findTransactions(Long organizationId, Long customerId, int limit, int offset);
}
