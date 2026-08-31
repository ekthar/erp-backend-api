package com.none.erp.accounting.domain.validation;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.AccountGroup;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.Set;

@Component
public class AccountGroupParentValidator {

    private final AccountingRepository repository;

    public AccountGroupParentValidator(AccountingRepository repository) {
        this.repository = repository;
    }

    public void validate(Long parentId, Long organizationId, Long groupId) {
        if (parentId == null) {
            return;
        }
        if (groupId != null && groupId.equals(parentId)) {
            throw new AccountingExceptions.SelfParent();
        }
        if (!repository.existsGroupId(parentId, organizationId)) {
            throw new AccountingExceptions.InvalidParent(parentId);
        }
        if (groupId == null) {
            return;
        }
        Long cursor = parentId;
        Set<Long> visited = new HashSet<>();
        while (cursor != null) {
            if (cursor.equals(groupId)) {
                throw new AccountingExceptions.Cycle();
            }
            if (!visited.add(cursor)) {
                return;
            }
            AccountGroup parent = repository.findGroup(cursor, organizationId).orElse(null);
            cursor = parent == null ? null : parent.getParentId();
        }
    }
}
