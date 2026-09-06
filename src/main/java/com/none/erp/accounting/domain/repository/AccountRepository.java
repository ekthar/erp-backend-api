package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.Account;

import java.util.List;
import java.util.Optional;

public interface AccountRepository {

    boolean existsAccountCode(String code, Long organizationId);
    Optional<Account> findAccount(Long id, Long organizationId);
    List<Account> listAccounts(Long organizationId, int limit, int offset);
    long countAccounts(Long organizationId);
    Account createAccount(Account account);
    Optional<Account> updateAccount(Account account, Long expectedVersion);
    boolean accountIsActive(Long accountId, Long organizationId);
    boolean hasPostedJournalLines(Long accountId, Long organizationId);
    boolean deleteAccount(Long id, Long organizationId);
}
