package com.none.erp.bankrecon.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BankStatementServiceTest {

    private static final Long ORG = 42L;
    private static final Long USER = 7L;
    private static final Long BANK_ACCOUNT_ID = 5L;
    private static final LocalDate VALUE_DATE = LocalDate.of(2026, 8, 10);

    @Mock
    private BankStatementRepository statementRepository;

    @Mock
    private BankStatementLineRepository lineRepository;

    @Mock
    private BankLedgerQueryRepository ledgerQueryRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private BankStatementService statementService;

    @BeforeEach
    void setUp() {
        statementService = new BankStatementService(
                statementRepository,
                lineRepository,
                ledgerQueryRepository,
                new BankStatementCsvParser(),
                auditLogWriter,
                new ObjectMapper(),
                5);
        CurrentUserContext.set(USER, ORG);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    // ------------------------------------------------------------------ create / delete

    @Test
    void createInsertsOpenStatementWithUnmatchedLinesAndDerivesDates() {
        when(statementRepository.existsByStatementRef(ORG, "AUG-2026")).thenReturn(false);
        when(statementRepository.insert(any(BankStatement.class)))
                .thenAnswer(invocation -> {
                    BankStatement saved = invocation.getArgument(0);
                    saved.setId(10L);
                    return saved;
                });
        when(lineRepository.insertAll(eq(ORG), eq(10L), anyList()))
                .thenAnswer(invocation -> invocation.getArgument(2));
        when(statementRepository.findHeaderById(10L, ORG))
                .thenReturn(Optional.of(headerRow(10L, "OPEN")));
        when(lineRepository.findByStatementId(10L, ORG))
                .thenReturn(List.of(line(100L, 1, "100.00"), line(101L, 2, "-40.00")));

        BankReconDto.StatementDetailResponse response = statementService.create(
                new BankReconDto.StatementCreateRequest(BANK_ACCOUNT_ID, "AUG-2026", null, null,
                        List.of(
                                new BankReconDto.LineInput(1, LocalDate.of(2026, 8, 1), "DEPOSIT", "REF-1", new BigDecimal("100.00")),
                                new BankReconDto.LineInput(2, LocalDate.of(2026, 8, 31), "CHARGE", null, new BigDecimal("-40.00")))));

        assertThat(response.statement().id()).isEqualTo(10L);
        assertThat(response.statement().bankAccountName()).isEqualTo("HDFC Current");
        assertThat(response.lines()).hasSize(2);

        ArgumentCaptor<BankStatement> captor = ArgumentCaptor.forClass(BankStatement.class);
        verify(statementRepository).insert(captor.capture());
        BankStatement saved = captor.getValue();
        assertThat(saved.getStatus()).isEqualTo(BankStatement.STATUS_OPEN);
        assertThat(saved.getVersion()).isZero();
        assertThat(saved.getFromDate()).isEqualTo(LocalDate.of(2026, 8, 1));
        assertThat(saved.getToDate()).isEqualTo(LocalDate.of(2026, 8, 31));
        assertThat(saved.getImportedBy()).isEqualTo(USER);

        ArgumentCaptor<List<BankStatementLine>> lineCaptor = ArgumentCaptor.captor();
        verify(lineRepository).insertAll(eq(ORG), eq(10L), lineCaptor.capture());
        assertThat(lineCaptor.getValue())
                .allSatisfy(line -> assertThat(line.getMatchStatus()).isEqualTo(BankStatementLine.MATCH_UNMATCHED));
    }

    @Test
    void createRejectsDuplicateStatementRef() {
        when(statementRepository.existsByStatementRef(ORG, "AUG-2026")).thenReturn(true);

        assertThatThrownBy(() -> statementService.create(request("AUG-2026")))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("AUG-2026");

        verify(statementRepository, never()).insert(any(BankStatement.class));
    }

    @Test
    void createRejectsZeroAmountLines() {
        assertThatThrownBy(() -> statementService.create(
                new BankReconDto.StatementCreateRequest(BANK_ACCOUNT_ID, "AUG-2026", null, null,
                        List.of(new BankReconDto.LineInput(1, VALUE_DATE, null, null, BigDecimal.ZERO)))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("zero");

        verify(statementRepository, never()).insert(any(BankStatement.class));
    }

    @Test
    void deleteRejectsReconciledStatements() {
        when(statementRepository.findById(10L, ORG))
                .thenReturn(Optional.of(statement(10L, BankStatement.STATUS_RECONCILED)));

        assertThatThrownBy(() -> statementService.delete(10L, 0L))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("RECONCILED");

        verify(statementRepository, never()).deleteById(anyLong(), anyLong(), anyLong());
    }

    @Test
    void deleteRejectsStatementsWithMatchedOrIgnoredLines() {
        when(statementRepository.findById(10L, ORG))
                .thenReturn(Optional.of(statement(10L, BankStatement.STATUS_OPEN)));
        BankStatementLine ignored = line(100L, 1, "100.00");
        ignored.setMatchStatus(BankStatementLine.MATCH_IGNORED);
        when(lineRepository.findByStatementId(10L, ORG)).thenReturn(List.of(ignored));

        assertThatThrownBy(() -> statementService.delete(10L, 0L))
                .isInstanceOf(BankReconExceptions.InvalidState.class)
                .hasMessageContaining("matched or ignored");

        verify(statementRepository, never()).deleteById(anyLong(), anyLong(), anyLong());
    }

    @Test
    void deleteRemovesOpenFullyUnmatchedStatement() {
        when(statementRepository.findById(10L, ORG))
                .thenReturn(Optional.of(statement(10L, BankStatement.STATUS_OPEN)));
        when(lineRepository.findByStatementId(10L, ORG)).thenReturn(List.of(line(100L, 1, "100.00")));
        when(statementRepository.deleteById(10L, ORG, 0L)).thenReturn(true);

        statementService.delete(10L, 0L);

        verify(statementRepository).deleteById(10L, ORG, 0L);
        verify(auditLogWriter).write(eq(ORG), eq(USER), eq("BANK_STATEMENT"), eq(10L),
                eq("DELETE"), anyString(), any());
    }

    @Test
    void deleteWithStaleVersionIsAConflict() {
        when(statementRepository.findById(10L, ORG))
                .thenReturn(Optional.of(statement(10L, BankStatement.STATUS_OPEN)));
        when(lineRepository.findByStatementId(10L, ORG)).thenReturn(List.of());
        when(statementRepository.deleteById(10L, ORG, 3L)).thenReturn(false);

        assertThatThrownBy(() -> statementService.delete(10L, 3L))
                .isInstanceOf(BankReconExceptions.VersionConflict.class);
    }

    // ------------------------------------------------------------------ summary

    @Test
    void summaryCountsAndTotalsByMatchStatus() {
        BankStatementLine matchedIn = line(100L, 1, "500.00");
        matchedIn.setMatchStatus(BankStatementLine.MATCH_MATCHED);
        BankStatementLine matchedOut = line(101L, 2, "-80.00");
        matchedOut.setMatchStatus(BankStatementLine.MATCH_MATCHED);
        BankStatementLine unmatchedIn = line(102L, 3, "200.00");
        BankStatementLine unmatchedOut = line(103L, 4, "-25.00");
        BankStatementLine ignored = line(104L, 5, "-5.00");
        ignored.setMatchStatus(BankStatementLine.MATCH_IGNORED);

        when(statementRepository.findHeaderById(10L, ORG)).thenReturn(Optional.of(headerRow(10L, "OPEN")));
        when(lineRepository.findByStatementId(10L, ORG))
                .thenReturn(List.of(matchedIn, matchedOut, unmatchedIn, unmatchedOut, ignored));

        BankReconDto.StatementSummaryResponse summary = statementService.summary(10L);

        assertThat(summary.totalLines()).isEqualTo(5);
        assertThat(summary.matchedCount()).isEqualTo(2);
        assertThat(summary.unmatchedCount()).isEqualTo(2);
        assertThat(summary.ignoredCount()).isEqualTo(1);
        assertThat(summary.matchedMoneyIn()).isEqualByComparingTo("500.00");
        assertThat(summary.matchedMoneyOut()).isEqualByComparingTo("80.00");
        assertThat(summary.unmatchedMoneyIn()).isEqualByComparingTo("200.00");
        assertThat(summary.unmatchedMoneyOut()).isEqualByComparingTo("25.00");
    }

    // ------------------------------------------------------------------ auto-match

    @Nested
    class AutoMatch {

        @Test
        void prefersReferenceMatchOverCloserAmountOnlyCandidate() {
            BankStatementLine line = line(100L, 1, "500.00");
            line.setReferenceNo("TXN-1");
            // Amount-only candidate is 1 day away; reference candidate is 2 days away.
            BankLedgerQueryRepository.JournalCandidate amountOnly =
                    candidate(900L, 9000L, "JE-OTHER", VALUE_DATE.minusDays(1), "500.00", null);
            BankLedgerQueryRepository.JournalCandidate referenceMatch =
                    candidate(901L, 9010L, "TXN-1", VALUE_DATE.plusDays(2), "500.00", null);

            mockOpenStatementAndLines(List.of(line));
            when(ledgerQueryRepository.findPostedBankCandidates(eq(ORG), eq(BANK_ACCOUNT_ID), any(), any()))
                    .thenReturn(List.of(amountOnly, referenceMatch));
            when(lineRepository.updateMatch(eq(100L), eq(ORG), eq(BankStatementLine.TYPE_AUTO),
                    eq(901L), eq(USER), eq(0L)))
                    .thenAnswer(inv -> Optional.of(matched(line, 901L)));

            BankReconDto.AutoMatchResponse response = statementService.autoMatch(10L);

            assertThat(response.matchedCount()).isEqualTo(1);
            assertThat(response.unmatchedCount()).isZero();
            verify(lineRepository).updateMatch(eq(100L), eq(ORG), eq(BankStatementLine.TYPE_AUTO),
                    eq(901L), eq(USER), eq(0L));
        }

        @Test
        void ignoresCandidatesOutsideTheDateWindow() {
            BankStatementLine line = line(100L, 1, "500.00");
            BankLedgerQueryRepository.JournalCandidate tooFar =
                    candidate(900L, 9000L, "JE-1", VALUE_DATE.plusDays(6), "500.00", null);

            mockOpenStatementAndLines(List.of(line));
            when(ledgerQueryRepository.findPostedBankCandidates(eq(ORG), eq(BANK_ACCOUNT_ID), any(), any()))
                    .thenReturn(List.of(tooFar));

            BankReconDto.AutoMatchResponse response = statementService.autoMatch(10L);

            assertThat(response.matchedCount()).isZero();
            verify(lineRepository, never()).updateMatch(anyLong(), anyLong(), anyString(),
                    anyLong(), anyLong(), anyLong());
        }

        @Test
        void usesEachJournalLineOnlyOnce() {
            BankStatementLine first = line(100L, 1, "500.00");
            BankStatementLine second = line(101L, 2, "500.00");
            BankLedgerQueryRepository.JournalCandidate candidate =
                    candidate(900L, 9000L, "JE-1", VALUE_DATE, "500.00", null);

            mockOpenStatementAndLines(List.of(first, second));
            when(ledgerQueryRepository.findPostedBankCandidates(eq(ORG), eq(BANK_ACCOUNT_ID), any(), any()))
                    .thenReturn(List.of(candidate));
            when(lineRepository.updateMatch(eq(100L), eq(ORG), eq(BankStatementLine.TYPE_AUTO),
                    eq(900L), eq(USER), eq(0L)))
                    .thenAnswer(inv -> Optional.of(matched(first, 900L)));

            BankReconDto.AutoMatchResponse response = statementService.autoMatch(10L);

            assertThat(response.matchedCount()).isEqualTo(1);
            assertThat(response.unmatchedCount()).isEqualTo(1);
            verify(lineRepository, never()).updateMatch(eq(101L), anyLong(), anyString(),
                    anyLong(), anyLong(), anyLong());
        }

        @Test
        void honoursTheBankLedgerSignConvention() {
            // Money in (positive) must match a positive bank-side signed amount (DEBIT);
            // money out (negative) must match a negative one (CREDIT).
            BankStatementLine moneyIn = line(100L, 1, "300.00");
            BankStatementLine moneyOut = line(101L, 2, "-300.00");
            BankLedgerQueryRepository.JournalCandidate debitCandidate =
                    candidate(900L, 9000L, "JE-IN", VALUE_DATE, "300.00", null);
            BankLedgerQueryRepository.JournalCandidate creditCandidate =
                    candidate(901L, 9010L, "JE-OUT", VALUE_DATE, "-300.00", null);

            mockOpenStatementAndLines(List.of(moneyIn, moneyOut));
            when(ledgerQueryRepository.findPostedBankCandidates(eq(ORG), eq(BANK_ACCOUNT_ID), any(), any()))
                    .thenReturn(List.of(debitCandidate, creditCandidate));
            when(lineRepository.updateMatch(eq(100L), eq(ORG), eq(BankStatementLine.TYPE_AUTO),
                    eq(900L), eq(USER), eq(0L)))
                    .thenAnswer(inv -> Optional.of(matched(moneyIn, 900L)));
            when(lineRepository.updateMatch(eq(101L), eq(ORG), eq(BankStatementLine.TYPE_AUTO),
                    eq(901L), eq(USER), eq(0L)))
                    .thenAnswer(inv -> Optional.of(matched(moneyOut, 901L)));

            BankReconDto.AutoMatchResponse response = statementService.autoMatch(10L);

            assertThat(response.matchedCount()).isEqualTo(2);
            verify(lineRepository).updateMatch(eq(100L), eq(ORG), eq(BankStatementLine.TYPE_AUTO),
                    eq(900L), eq(USER), eq(0L));
            verify(lineRepository).updateMatch(eq(101L), eq(ORG), eq(BankStatementLine.TYPE_AUTO),
                    eq(901L), eq(USER), eq(0L));
        }

        @Test
        void neverMatchesOppositeSigns() {
            BankStatementLine moneyIn = line(100L, 1, "300.00");
            BankLedgerQueryRepository.JournalCandidate creditCandidate =
                    candidate(900L, 9000L, "JE-OUT", VALUE_DATE, "-300.00", null);

            mockOpenStatementAndLines(List.of(moneyIn));
            when(ledgerQueryRepository.findPostedBankCandidates(eq(ORG), eq(BANK_ACCOUNT_ID), any(), any()))
                    .thenReturn(List.of(creditCandidate));

            BankReconDto.AutoMatchResponse response = statementService.autoMatch(10L);

            assertThat(response.matchedCount()).isZero();
            verify(lineRepository, never()).updateMatch(anyLong(), anyLong(), anyString(),
                    anyLong(), anyLong(), anyLong());
        }

        @Test
        void rejectsReconciledStatements() {
            when(statementRepository.findById(10L, ORG))
                    .thenReturn(Optional.of(statement(10L, BankStatement.STATUS_RECONCILED)));

            assertThatThrownBy(() -> statementService.autoMatch(10L))
                    .isInstanceOf(BankReconExceptions.InvalidState.class)
                    .hasMessageContaining("OPEN");
        }

        @Test
        void matchingNeverPostsToTheLedger() {
            BankStatementLine line = line(100L, 1, "500.00");
            mockOpenStatementAndLines(List.of(line));
            when(ledgerQueryRepository.findPostedBankCandidates(eq(ORG), eq(BANK_ACCOUNT_ID), any(), any()))
                    .thenReturn(List.of());

            statementService.autoMatch(10L);

            // The ledger query port is read-only; there is no posting dependency in
            // this service at all (auto-match is a reconciliation view, not a posting).
            verify(lineRepository, never()).updateMatch(anyLong(), anyLong(), anyString(),
                    anyLong(), anyLong(), anyLong());
        }
    }

    // ------------------------------------------------------------------ helpers

    private BankReconDto.StatementCreateRequest request(String statementRef) {
        return new BankReconDto.StatementCreateRequest(BANK_ACCOUNT_ID, statementRef, VALUE_DATE, VALUE_DATE,
                List.of(new BankReconDto.LineInput(1, VALUE_DATE, "DEPOSIT", "REF-1", new BigDecimal("100.00"))));
    }

    private void mockOpenStatementAndLines(List<BankStatementLine> lines) {
        when(statementRepository.findById(10L, ORG))
                .thenReturn(Optional.of(statement(10L, BankStatement.STATUS_OPEN)));
        when(lineRepository.findByStatementId(10L, ORG)).thenReturn(lines);
    }

    private BankStatement statement(Long id, String status) {
        return new BankStatement(id, ORG, BANK_ACCOUNT_ID, "AUG-2026",
                LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31),
                USER, OffsetDateTime.now(), status, 0L, USER, USER,
                OffsetDateTime.now(), OffsetDateTime.now());
    }

    private BankStatementLine line(Long id, int lineNo, String amount) {
        return new BankStatementLine(id, ORG, 10L, lineNo, VALUE_DATE, "DESCRIPTION", null,
                new BigDecimal(amount), BankStatementLine.MATCH_UNMATCHED, null, null, null, null,
                null, 0L, USER, USER, OffsetDateTime.now(), OffsetDateTime.now());
    }

    private BankStatementLine matched(BankStatementLine line, Long journalEntryId) {
        line.setMatchStatus(BankStatementLine.MATCH_MATCHED);
        line.setMatchType(BankStatementLine.TYPE_AUTO);
        line.setMatchedJournalEntryId(journalEntryId);
        line.setMatchedAt(OffsetDateTime.now());
        line.setMatchedBy(USER);
        line.setVersion(line.getVersion() + 1);
        return line;
    }

    private BankLedgerQueryRepository.JournalCandidate candidate(Long journalEntryId, Long journalLineId,
                                                                 String entryNo, LocalDate entryDate,
                                                                 String signedAmount, String referenceNo) {
        return new BankLedgerQueryRepository.JournalCandidate(journalEntryId, journalLineId, entryNo,
                entryDate, new BigDecimal(signedAmount), referenceNo, "MANUAL", null);
    }

    private BankStatementRepository.StatementRow headerRow(Long id, String status) {
        return new BankStatementRepository.StatementRow(id, ORG, BANK_ACCOUNT_ID, "HDFC Current",
                "AUG-2026", LocalDate.of(2026, 8, 1), LocalDate.of(2026, 8, 31),
                USER, OffsetDateTime.now(), status, 0L, USER, USER,
                OffsetDateTime.now(), OffsetDateTime.now());
    }
}
