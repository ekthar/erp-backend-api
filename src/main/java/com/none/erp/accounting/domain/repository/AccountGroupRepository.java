package com.none.erp.accounting.domain.repository;

import com.none.erp.accounting.domain.model.AccountGroup;
import com.none.erp.shared.domain.security.DataScopeType;

import java.util.List;
import java.util.Optional;

public interface AccountGroupRepository {

    boolean existsGroupCode(String code, Long organizationId);
    boolean existsGroupId(Long id, Long organizationId);
    Optional<AccountGroup> findGroup(Long id, Long organizationId);
    List<AccountGroup> listGroups(Long organizationId, int limit, int offset, DataScopeType scope);
    long countGroups(Long organizationId, DataScopeType scope);
    AccountGroup createGroup(AccountGroup group);
    Optional<AccountGroup> updateGroup(AccountGroup group, Long expectedVersion);
    boolean hasChildGroups(Long id, Long organizationId);
    boolean hasAccounts(Long id, Long organizationId);
    boolean deleteGroup(Long id, Long organizationId);
}
