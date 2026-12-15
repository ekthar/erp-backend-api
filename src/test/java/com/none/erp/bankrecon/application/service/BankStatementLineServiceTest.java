package com.none.erp.bankrecon.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.contract.LedgerPostingContract;
import com.none.erp.bankrecon.application.dto.BankReconDto;
import com.none.erp.bankrecon.domain.exception.BankReconExceptions;
import com.none.erp.bankrecon.domain.model.BankStatement;
import com.none.erp.bankrecon.domain.model.BankStatementLine;
import com.none.erp.bankrecon.domain.repository.BankLedgerQueryRepository;
import com.none.erp.bankrecon.domain.repository.BankStatementLineRepository;
import com.none.erp.bankrecon.domain.repository.BankStatementRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BankStatementLineServiceTest {

    private static final Long ORG = 42L;
    private static final Long USER = 7L;
    private static final Long BANK_ACCOUNT_ID = 5L;
    private static final Long STATEMENT_ID = 10L;
    private static final Long LINE_ID = 100L;
    private static final LocalDate VALUE_DATE = LocalDate.of(2026, 8, 10);

    @Mock
    private BankStatementRepository statementRepository;

    @Mock
    private BankStatementLineRepository lineRepository;

    @Mock
    private BankLedgerQueryRepository ledgerQueryRepository;

    @Mock
    private LedgerPostingContract ledgerPostingContract;

    @Mock
    private AuditLogWriter auditLogWriter;

    private BankStatementLineService lineService;

    @BeforeEach
    void setUp() {
        lineService = new BankStatementLineService(
                statementRepository,
                lineRepository,
                ledgerQueryRepository,
                ledgerPostingContract,
                auditLogWriter,
                new ObjectMapper());
        CurrentUserContext.set(USER, ORG);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    // ------------------------------------------------------------------ manual match

    @Test
    void manualMatchRequiresAPostedEntryOnTheBankAccount() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(ledgerQueryRepository.findBankLedgerEntry(ORG, 900L, BANK_ACCOUNT_ID))
                .thenReturn(Optional.of(new BankLedgerQueryRepository.BankLedgerEntry(
                        900L, "JE-900", "DRAFT", true, new BigDecimal("500.00"))));

        assertThatThrownBy(() -> lineService.match(LINE_ID, new BankReconDto.MatchRequest(900L, 0L)))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("not POSTED");

        verify(lineRepository, never()).updateMatch(anyLong(), anyLong(), anyString(),
                anyLong(), anyLong(), anyLong());
    }

    @Test
    void manualMatchRejectsEntriesWithoutABankAccountLine() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(ledgerQueryRepository.findBankLedgerEntry(ORG, 900L, BANK_ACCOUNT_ID))
                .thenReturn(Optional.of(new BankLedgerQueryRepository.BankLedgerEntry(
                        900L, "JE-900", "POSTED", false, BigDecimal.ZERO)));

        assertThatThrownBy(() -> lineService.match(LINE_ID, new BankReconDto.MatchRequest(900L, 0L)))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("no line on bank account");
    }

    @Test
    void manualMatchRejectsUnknownJournalEntries() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(ledgerQueryRepository.findBankLedgerEntry(ORG, 999L, BANK_ACCOUNT_ID))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> lineService.match(LINE_ID, new BankReconDto.MatchRequest(999L, 0L)))
                .isInstanceOf(BankReconExceptions.NotFound.class)
                .hasMessageContaining("999");
    }

    @Test
    void manualMatchMarksTheLineMatchedManual() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(ledgerQueryRepository.findBankLedgerEntry(ORG, 900L, BANK_ACCOUNT_ID))
                .thenReturn(Optional.of(new BankLedgerQueryRepository.BankLedgerEntry(
                        900L, "JE-900", "POSTED", true, new BigDecimal("500.00"))));
        when(lineRepository.updateMatch(LINE_ID, ORG, BankStatementLine.TYPE_MANUAL, 900L, USER, 0L))
                .thenReturn(Optional.of(line("500.00", BankStatementLine.MATCH_MATCHED,
                        BankStatementLine.TYPE_MANUAL, 900L)));

        BankReconDto.LineResponse response = lineService.match(LINE_ID, new BankReconDto.MatchRequest(900L, 0L));

        assertThat(response.matchStatus()).isEqualTo(BankStatementLine.MATCH_MATCHED);
        assertThat(response.matchType()).isEqualTo(BankStatementLine.TYPE_MANUAL);
        assertThat(response.matchedJournalEntryId()).isEqualTo(900L);
    }

    @Test
    void manualMatchRejectsAlreadyMatchedLines() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_MATCHED,
                BankStatementLine.TYPE_AUTO, 800L);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));

        assertThatThrownBy(() -> lineService.match(LINE_ID, new BankReconDto.MatchRequest(900L, 0L)))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("UNMATCHED");
    }

    @Test
    void manualMatchWithStaleVersionIsAConflict() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(ledgerQueryRepository.findBankLedgerEntry(ORG, 900L, BANK_ACCOUNT_ID))
                .thenReturn(Optional.of(new BankLedgerQueryRepository.BankLedgerEntry(
                        900L, "JE-900", "POSTED", true, new BigDecimal("500.00"))));
        when(lineRepository.updateMatch(LINE_ID, ORG, BankStatementLine.TYPE_MANUAL, 900L, USER, 3L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> lineService.match(LINE_ID, new BankReconDto.MatchRequest(900L, 3L)))
                .isInstanceOf(BankReconExceptions.VersionConflict.class);
    }

    // ------------------------------------------------------------------ unmatch / ignore

    @Test
    void unmatchClearsAutoAndManualMatches() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_MATCHED,
                BankStatementLine.TYPE_AUTO, 800L);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(lineRepository.clearMatch(LINE_ID, ORG, USER, 0L))
                .thenReturn(Optional.of(line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null)));

        BankReconDto.LineResponse response = lineService.unmatch(LINE_ID, 0L);

        assertThat(response.matchStatus()).isEqualTo(BankStatementLine.MATCH_UNMATCHED);
        assertThat(response.matchType()).isNull();
        verify(lineRepository).clearMatch(LINE_ID, ORG, USER, 0L);
    }

    @Test
    void unmatchRejectsPostedLines() {
        BankStatementLine line = line("-250.00", BankStatementLine.MATCH_MATCHED,
                BankStatementLine.TYPE_POSTED, 900L);
        line.setPostedJournalEntryId(900L);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));

        assertThatThrownBy(() -> lineService.unmatch(LINE_ID, 0L))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("posted");

        verify(lineRepository, never()).clearMatch(anyLong(), anyLong(), anyLong(), anyLong());
    }

    @Test
    void unmatchRejectsUnmatchedLines() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));

        assertThatThrownBy(() -> lineService.unmatch(LINE_ID, 0L))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("MATCHED");
    }

    @Test
    void ignoreRequiresUnmatchedLines() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_MATCHED,
                BankStatementLine.TYPE_AUTO, 800L);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));

        assertThatThrownBy(() -> lineService.ignore(LINE_ID, 0L))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("UNMATCHED");

        verify(lineRepository, never()).updateStatus(anyLong(), anyLong(), anyString(),
                anyLong(), anyLong());
    }

    @Test
    void ignoreMarksUnmatchedLinesIgnored() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(lineRepository.updateStatus(LINE_ID, ORG, BankStatementLine.MATCH_IGNORED, USER, 0L))
                .thenReturn(Optional.of(line("500.00", BankStatementLine.MATCH_IGNORED, null, null)));

        BankReconDto.LineResponse response = lineService.ignore(LINE_ID, 0L);

        assertThat(response.matchStatus()).isEqualTo(BankStatementLine.MATCH_IGNORED);
    }

    @Test
    void unignoreRequiresIgnoredLines() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));

        assertThatThrownBy(() -> lineService.unignore(LINE_ID, 0L))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("IGNORED");
    }

    @Test
    void lineChangesAreRejectedOnReconciledStatements() {
        BankStatementLine line = line("500.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(statement(BankStatement.STATUS_RECONCILED)));

        assertThatThrownBy(() -> lineService.ignore(LINE_ID, 0L))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("RECONCILED");
    }

    // ------------------------------------------------------------------ unmatched posting

    @Test
    void postingMoneyInDebitsBankAndCreditsCounterLedger() {
        // Interest credit: statement line +75.00 -> DEBIT bank, CREDIT interest income.
        BankStatementLine line = line("75.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(900L);
        BankStatementLine posted = line("75.00", BankStatementLine.MATCH_MATCHED,
                BankStatementLine.TYPE_POSTED, 900L);
        posted.setPostedJournalEntryId(900L);
        when(lineRepository.markPosted(LINE_ID, ORG, 900L, USER, 0L))
                .thenReturn(Optional.of(posted));

        BankReconDto.LineResponse response = lineService.post(LINE_ID,
                new BankReconDto.PostRequest(6L, "Quarterly interest", 0L));

        assertThat(response.matchType()).isEqualTo(BankStatementLine.TYPE_POSTED);
        assertThat(response.postedJournalEntryId()).isEqualTo(900L);

        ArgumentCaptor<LedgerPostingContract.LedgerPostingCommand> captor =
                ArgumentCaptor.forClass(LedgerPostingContract.LedgerPostingCommand.class);
        verify(ledgerPostingContract).postBalancedEntry(captor.capture());
        LedgerPostingContract.LedgerPostingCommand command = captor.getValue();
        assertThat(command.organizationId()).isEqualTo(ORG);
        assertThat(command.sourceType()).isEqualTo("BANK_RECON_LINE");
        assertThat(command.sourceId()).isEqualTo(LINE_ID);
        assertThat(command.entryDate()).isEqualTo(VALUE_DATE);
        assertThat(command.narration()).isEqualTo("Quarterly interest");
        assertThat(command.lines()).hasSize(2);
        assertThat(command.lines().get(0).accountId()).isEqualTo(BANK_ACCOUNT_ID);
        assertThat(command.lines().get(0).debit()).isEqualByComparingTo("75.00");
        assertThat(command.lines().get(0).credit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(command.lines().get(1).accountId()).isEqualTo(6L);
        assertThat(command.lines().get(1).debit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(command.lines().get(1).credit()).isEqualByComparingTo("75.00");
    }

    @Test
    void postingMoneyOutDebitsCounterLedgerAndCreditsBank() {
        // Bank charge: statement line -250.00 -> DEBIT bank charges expense, CREDIT bank.
        BankStatementLine line = line("-250.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(901L);
        when(lineRepository.markPosted(LINE_ID, ORG, 901L, USER, 0L))
                .thenReturn(Optional.of(line("-250.00", BankStatementLine.MATCH_MATCHED,
                        BankStatementLine.TYPE_POSTED, 901L)));

        lineService.post(LINE_ID, new BankReconDto.PostRequest(6L, null, 0L));

        ArgumentCaptor<LedgerPostingContract.LedgerPostingCommand> captor =
                ArgumentCaptor.forClass(LedgerPostingContract.LedgerPostingCommand.class);
        verify(ledgerPostingContract).postBalancedEntry(captor.capture());
        LedgerPostingContract.LedgerPostingCommand command = captor.getValue();
        assertThat(command.lines().get(0).accountId()).isEqualTo(BANK_ACCOUNT_ID);
        assertThat(command.lines().get(0).debit()).isEqualByComparingTo(BigDecimal.ZERO);
        assertThat(command.lines().get(0).credit()).isEqualByComparingTo("250.00");
        assertThat(command.lines().get(1).accountId()).isEqualTo(6L);
        assertThat(command.lines().get(1).debit()).isEqualByComparingTo("250.00");
        assertThat(command.lines().get(1).credit()).isEqualByComparingTo(BigDecimal.ZERO);
        // Default narration mentions the statement reference.
        assertThat(command.narration()).contains("AUG-2026");
    }

    @Test
    void postingIsIdempotentForAlreadyPostedLines() {
        BankStatementLine line = line("-250.00", BankStatementLine.MATCH_MATCHED,
                BankStatementLine.TYPE_POSTED, 900L);
        line.setPostedJournalEntryId(900L);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));

        BankReconDto.LineResponse response = lineService.post(LINE_ID,
                new BankReconDto.PostRequest(6L, "retry", 0L));

        assertThat(response.postedJournalEntryId()).isEqualTo(900L);
        verify(ledgerPostingContract, never()).postBalancedEntry(any());
        verify(lineRepository, never()).markPosted(anyLong(), anyLong(), anyLong(), anyLong(), anyLong());
    }

    @Test
    void postingRejectsAlreadyMatchedLines() {
        BankStatementLine line = line("-250.00", BankStatementLine.MATCH_MATCHED,
                BankStatementLine.TYPE_MANUAL, 800L);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));

        assertThatThrownBy(() -> lineService.post(LINE_ID,
                new BankReconDto.PostRequest(6L, null, 0L)))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("UNMATCHED");

        verify(ledgerPostingContract, never()).postBalancedEntry(any());
    }

    @Test
    void postingWithStaleVersionIsAConflict() {
        BankStatementLine line = line("-250.00", BankStatementLine.MATCH_UNMATCHED, null, null);
        when(lineRepository.findById(LINE_ID, ORG)).thenReturn(Optional.of(line));
        when(statementRepository.findById(STATEMENT_ID, ORG))
                .thenReturn(Optional.of(openStatement()));
        when(ledgerPostingContract.postBalancedEntry(any())).thenReturn(902L);
        when(lineRepository.markPosted(LINE_ID, ORG, 902L, USER, 5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> lineService.post(LINE_ID,
                new BankReconDto.PostRequest(6L, null, 5L)))
                .isInstanceOf(BankReconExceptions.VersionConflict.class);
    }

    // ------------------------------------------------------------------ helpers

    private BankStatement openStatement() {
        return statement(BankStatement.STATUS_OPEN);
    }

    private BankStatement statement(String status) {
        return new BankStatement(STATEMENT_ID, ORG, BANK_ACCOUNT_ID, "AUG-2026",
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31),
                USER, OffsetDateTime.now(), status, 0L, USER, USER,
                OffsetDateTime.now(), OffsetDateTime.now());
    }

    private BankStatementLine line(String amount, String matchStatus, String matchType,
                                   Long matchedJournalEntryId) {
        return new BankStatementLine(LINE_ID, ORG, STATEMENT_ID, 1, VALUE_DATE,
                "BANK CHARGES", "REF-1", new BigDecimal(amount), matchStatus,
                matchedJournalEntryId, null, matchType == null ? null : USER, matchType,
                null, 0L, USER, USER, OffsetDateTime.now(), OffsetDateTime.now());
    }
}
