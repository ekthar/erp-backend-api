package com.none.erp.accounting.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.Account;
import com.none.erp.accounting.domain.model.AccountGroup;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.none.erp.accounting.domain.validation.AccountGroupParentValidator;
import com.none.erp.shared.domain.security.DataScopeType;
import com.none.erp.shared.infrastructure.security.SecurityUtils;

@ExtendWith(MockitoExtension.class)
class AccountingServiceTest {

    @Mock AccountingRepository repository;
    @Mock JournalPostingEngine postingEngine;
    @Mock AuditLogWriter audit;
    @Mock SecurityUtils securityUtils;
    AccountingService service;

    @org.junit.jupiter.api.BeforeEach
    void setUp() {
        service = new AccountingService(repository, postingEngine, audit, new ObjectMapper(),
                new AccountGroupParentValidator(repository), securityUtils);
    }

    @AfterEach
    void clear() {
        CurrentUserContext.clear();
    }

    private AccountGroup group(Long id, Long org, Long version, Long parentId) {
        return group(id, org, version, parentId, false);
    }

    private AccountGroup group(Long id, Long org, Long version, Long parentId, boolean system) {
        OffsetDateTime now = OffsetDateTime.now();
        return new AccountGroup(id, org, parentId, "ASSETS", "Assets", "AST", "ASSET", system, true,
                version, now, now, 1L, 1L);
    }

    private Account account(Long id, Long org, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Account(id, org, 5L, "CASH", "Cash", "ASSET", "INR", false, true, version, now, now, 1L, 1L);
    }

    @Test
    void createAccountRejectsGroupFromAnotherOrganization() {
        CurrentUserContext.set(7L, 42L);
        when(repository.existsGroupId(9L, 42L)).thenReturn(false);
        assertThatThrownBy(() -> service.createAccount(
                new AccountingDto.CreateAccountRequest(9L, "CASH", "Cash", "ASSET", "INR", false)))
                .isInstanceOf(AccountingExceptions.InvalidParent.class);
        verify(repository, never()).createAccount(any());
    }

    @Test
    void createAccountRejectsDuplicateCode() {
        CurrentUserContext.set(7L, 42L);
        when(repository.existsGroupId(5L, 42L)).thenReturn(true);
        when(repository.existsAccountCode("CASH", 42L)).thenReturn(true);
        assertThatThrownBy(() -> service.createAccount(
                new AccountingDto.CreateAccountRequest(5L, " cash ", "Cash", "asset", "inr", false)))
                .isInstanceOf(AccountingExceptions.AlreadyExists.class);
        verify(repository, never()).createAccount(any());
    }

    @Test
    void createAccountScopesToOrganizationAndAudits() {
        CurrentUserContext.set(7L, 42L);
        when(repository.existsGroupId(5L, 42L)).thenReturn(true);
        when(repository.existsAccountCode("CASH", 42L)).thenReturn(false);
        when(repository.createAccount(any())).thenAnswer(i -> {
            Account a = i.getArgument(0);
            return account(200L, a.getOrganizationId(), a.getVersion());
        });
        var response = service.createAccount(new AccountingDto.CreateAccountRequest(5L, " cash ", "Cash", "asset", "inr", false));
        assertThat(response.organizationId()).isEqualTo(42L);
        assertThat(response.code()).isEqualTo("CASH");
        verify(audit).write(eq(42L), eq(7L), eq("ACCOUNT"), eq(200L), eq("CREATE"), isNull(), anyString());
    }

    @Test
    void updateAccountReturnsConflictWhenVersionStale() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findAccount(200L, 42L)).thenReturn(Optional.of(account(200L, 42L, 3L)));
        when(repository.existsGroupId(5L, 42L)).thenReturn(true);
        when(repository.updateAccount(any(), eq(2L))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.updateAccount(200L,
                new AccountingDto.UpdateAccountRequest("Cash", 5L, false, true, 2L)))
                .isInstanceOf(AccountingExceptions.VersionConflict.class);
        verify(audit, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void deactivateAccountFlipsActiveFlag() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findAccount(200L, 42L)).thenReturn(Optional.of(account(200L, 42L, 3L)));
        when(repository.existsGroupId(5L, 42L)).thenReturn(true);
        when(repository.updateAccount(any(), eq(3L))).thenAnswer(i -> {
            Account a = i.getArgument(0);
            return Optional.of(a);
        });
        var response = service.updateAccount(200L, new AccountingDto.UpdateAccountRequest("Cash", 5L, false, false, 3L));
        assertThat(response.active()).isFalse();
        verify(audit).write(eq(42L), eq(7L), eq("ACCOUNT"), eq(200L), eq("UPDATE"), anyString(), anyString());
    }

    @Test
    void updateGroupRejectsSelfParent() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findGroup(100L, 42L)).thenReturn(Optional.of(group(100L, 42L, 1L, null)));
        assertThatThrownBy(() -> service.updateGroup(100L,
                new AccountingDto.UpdateAccountGroupRequest("Assets", "AST", 100L, "ASSET", true, 1L)))
                .isInstanceOf(AccountingExceptions.SelfParent.class);
        verify(repository, never()).updateGroup(any(), any());
    }

    @Test
    void updateGroupRejectsCycle() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findGroup(100L, 42L)).thenReturn(Optional.of(group(100L, 42L, 3L, null)));
        when(repository.existsGroupId(101L, 42L)).thenReturn(true);
        when(repository.findGroup(101L, 42L)).thenReturn(Optional.of(group(101L, 42L, 1L, 100L)));
        assertThatThrownBy(() -> service.updateGroup(100L,
                new AccountingDto.UpdateAccountGroupRequest("Assets", "AST", 101L, "ASSET", true, 3L)))
                .isInstanceOf(AccountingExceptions.Cycle.class);
        verify(repository, never()).updateGroup(any(), any());
    }

    @Test
    void getAccountNotFoundThrows() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findAccount(999L, 42L)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.getAccount(999L)).isInstanceOf(AccountingExceptions.NotFound.class);
    }

    @Test
    void deleteGroupRejectsSystemGroups() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findGroup(100L, 42L)).thenReturn(Optional.of(group(100L, 42L, 1L, null, true)));
        assertThatThrownBy(() -> service.deleteGroup(100L))
                .isInstanceOf(AccountingExceptions.InUse.class)
                .hasMessageContaining("System");
        verify(repository, never()).deleteGroup(any(), any());
    }

    @Test
    void deleteGroupRejectsGroupWithChildren() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findGroup(100L, 42L)).thenReturn(Optional.of(group(100L, 42L, 1L, null)));
        when(repository.hasChildGroups(100L, 42L)).thenReturn(true);
        assertThatThrownBy(() -> service.deleteGroup(100L))
                .isInstanceOf(AccountingExceptions.InUse.class)
                .hasMessageContaining("child");
        verify(repository, never()).deleteGroup(any(), any());
    }

    @Test
    void deleteGroupRejectsGroupWithAccounts() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findGroup(100L, 42L)).thenReturn(Optional.of(group(100L, 42L, 1L, null)));
        when(repository.hasChildGroups(100L, 42L)).thenReturn(false);
        when(repository.hasAccounts(100L, 42L)).thenReturn(true);
        assertThatThrownBy(() -> service.deleteGroup(100L))
                .isInstanceOf(AccountingExceptions.InUse.class)
                .hasMessageContaining("accounts");
        verify(repository, never()).deleteGroup(any(), any());
    }

    @Test
    void deleteGroupRemovesUnreferencedGroupAndAudits() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findGroup(100L, 42L)).thenReturn(Optional.of(group(100L, 42L, 1L, null)));
        when(repository.hasChildGroups(100L, 42L)).thenReturn(false);
        when(repository.hasAccounts(100L, 42L)).thenReturn(false);
        when(repository.deleteGroup(100L, 42L)).thenReturn(true);
        service.deleteGroup(100L);
        verify(audit).write(eq(42L), eq(7L), eq("ACCOUNT_GROUP"), eq(100L), eq("DELETE"), anyString(), isNull());
    }

    @Test
    void deleteAccountRejectsAccountWithPostedJournalLines() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findAccount(200L, 42L)).thenReturn(Optional.of(account(200L, 42L, 3L)));
        when(repository.hasPostedJournalLines(200L, 42L)).thenReturn(true);
        assertThatThrownBy(() -> service.deleteAccount(200L))
                .isInstanceOf(AccountingExceptions.InUse.class)
                .hasMessageContaining("posted journal lines");
        verify(repository, never()).deleteAccount(any(), any());
    }

    @Test
    void createGroupPersistsShortName() {
        CurrentUserContext.set(7L, 42L);
        when(repository.existsGroupCode("ASSETS", 42L)).thenReturn(false);
        when(repository.createGroup(any())).thenAnswer(i -> i.getArgument(0));
        var response = service.createGroup(new AccountingDto.CreateAccountGroupRequest(
                null, " assets ", "Assets", "AST", "asset"));
        assertThat(response.shortName()).isEqualTo("AST");
        verify(repository).createGroup(any());
    }
}
