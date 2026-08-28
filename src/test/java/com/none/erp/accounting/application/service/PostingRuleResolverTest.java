package com.none.erp.accounting.application.service;

import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.PostingRule;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PostingRuleResolverTest {

    @Mock AccountingRepository repository;
    @InjectMocks PostingRuleResolver resolver;

    private PostingRule rule(Long accountId, boolean active) {
        OffsetDateTime now = OffsetDateTime.now();
        return new PostingRule(10L, 42L, "SALE", "REVENUE", accountId, active, 0L, now, now, 1L, 1L);
    }

    @Test
    void resolvesActiveMappedAccount() {
        when(repository.findPostingRule(42L, "SALE", "REVENUE")).thenReturn(Optional.of(rule(88L, true)));
        when(repository.accountIsActive(88L, 42L)).thenReturn(true);
        assertThat(resolver.resolveRequired(42L, "sale", "revenue")).isEqualTo(88L);
    }

    @Test
    void missingRuleFailsRequired() {
        when(repository.findPostingRule(42L, "SALE", "REVENUE")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> resolver.resolveRequired(42L, "SALE", "REVENUE"))
                .isInstanceOf(AccountingExceptions.PostingRuleMissing.class);
    }

    @Test
    void inactiveRuleIsAbsentForOptionalAndFailsRequired() {
        when(repository.findPostingRule(42L, "SALE", "REVENUE")).thenReturn(Optional.of(rule(88L, false)));
        assertThat(resolver.resolveOptional(42L, "SALE", "REVENUE")).isEmpty();
        assertThatThrownBy(() -> resolver.resolveRequired(42L, "SALE", "REVENUE"))
                .isInstanceOf(AccountingExceptions.PostingRuleMissing.class);
    }

    @Test
    void ruleMappingInactiveOrForeignAccountFails() {
        when(repository.findPostingRule(42L, "SALE", "REVENUE")).thenReturn(Optional.of(rule(88L, true)));
        when(repository.accountIsActive(88L, 42L)).thenReturn(false);
        assertThatThrownBy(() -> resolver.resolveRequired(42L, "SALE", "REVENUE"))
                .isInstanceOf(AccountingExceptions.PostingRuleMissing.class);
    }
}
