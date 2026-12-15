package com.none.erp.accounting.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.dto.AccountingDto;
import com.none.erp.accounting.domain.model.JournalEntry;
import com.none.erp.accounting.domain.repository.AccountingRepository;
import com.none.erp.accounting.domain.validation.AccountGroupParentValidator;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.security.SecurityUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * Mockito test of the keyset (cursor) list plumbing for journal entries: {@code afterId}
 * must flow into the repository's {@code listJournalEntriesAfter} overload and produce a
 * PageResponse with the documented "unknown totals" sentinel ({@code totalElements = -1}).
 * The jOOQ condition construction is thin DSLContext composition and is NOT exercised
 * here — that needs an integration test against a real database.
 */
@ExtendWith(MockitoExtension.class)
class AccountingServiceCursorListTest {

    private static final Long ORG = 42L;

    @Mock AccountingRepository repository;
    @Mock JournalPostingEngine postingEngine;
    @Mock AuditLogWriter audit;
    @Mock SecurityUtils securityUtils;
    AccountingService service;

    @BeforeEach
    void setUp() {
        service = new AccountingService(repository, postingEngine, audit, new ObjectMapper(),
                new AccountGroupParentValidator(repository), securityUtils);
    }

    @AfterEach
    void clear() {
        CurrentUserContext.clear();
    }

    @Test
    void cursorListDelegatesToListJournalEntriesAfterWithoutCountOrOffset() {
        CurrentUserContext.set(7L, ORG);
        when(repository.listJournalEntriesAfter(ORG, 1000L, 20)).thenReturn(List.of(entry(500L)));

        PageResponse<AccountingDto.JournalEntryResponse> response = service.listJournalEntries(1000L, 20);

        assertThat(response.totalElements()).isEqualTo(-1);
        assertThat(response.totalPages()).isZero();
        assertThat(response.content()).hasSize(1);
        assertThat(response.content().get(0).id()).isEqualTo(500L);
        verify(repository).listJournalEntriesAfter(ORG, 1000L, 20);
        verifyNoMoreInteractions(repository); // no countJournalEntries(), no listJournalEntries() in cursor mode
    }

    private static JournalEntry entry(Long id) {
        JournalEntry entry = new JournalEntry(ORG, null, LocalDate.of(2026, 9, 5),
                "MANUAL", null, "cursor test", "POSTED");
        entry.setId(id);
        entry.setEntryNo("JE-" + id);
        return entry;
    }
}
