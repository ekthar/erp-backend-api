package com.none.erp.accounting.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.accounting.application.dto.CostCenterDto;
import com.none.erp.accounting.domain.exception.AccountingExceptions;
import com.none.erp.accounting.domain.model.CostCenter;
import com.none.erp.accounting.domain.model.CostCenterReportRow;
import com.none.erp.accounting.domain.repository.CostCenterRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CostCenterServiceTest {

    @Mock CostCenterRepository repository;
    @Mock AuditLogWriter audit;
    CostCenterService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new CostCenterService(repository, audit, new ObjectMapper());
    }

    @AfterEach
    void clear() {
        CurrentUserContext.clear();
    }

    private CostCenter center(Long id, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new CostCenter(id, 42L, null, "RETAIL", "Retail Ops", true, version, now, now, 1L, 1L);
    }

    @Test
    void createNormalizesCodeAndAudits() {
        when(repository.existsCostCenterCode("RETAIL", 42L)).thenReturn(false);
        when(repository.createCostCenter(any())).thenAnswer(i -> i.getArgument(0));

        CostCenterDto.CostCenterResponse response = service.create(
                new CostCenterDto.CreateCostCenterRequest(null, " retail ", "Retail Ops"));

        assertThat(response.code()).isEqualTo("RETAIL");
        assertThat(response.organizationId()).isEqualTo(42L);
        assertThat(response.active()).isTrue();
        verify(audit).write(eq(42L), eq(7L), eq("COST_CENTER"), any(), eq("CREATE"), isNull(), anyString());
    }

    @Test
    void createRejectsDuplicateCode() {
        when(repository.existsCostCenterCode("RETAIL", 42L)).thenReturn(true);
        assertThatThrownBy(() -> service.create(
                new CostCenterDto.CreateCostCenterRequest(null, "RETAIL", "Retail Ops")))
                .isInstanceOf(AccountingExceptions.AlreadyExists.class);
        verify(repository, never()).createCostCenter(any());
    }

    @Test
    void createRejectsUnknownParent() {
        when(repository.existsCostCenterId(9L, 42L)).thenReturn(false);
        assertThatThrownBy(() -> service.create(
                new CostCenterDto.CreateCostCenterRequest(9L, "RETAIL", "Retail Ops")))
                .isInstanceOf(AccountingExceptions.InvalidParent.class);
    }

    @Test
    void updateRejectsSelfParent() {
        when(repository.findCostCenter(5L, 42L)).thenReturn(Optional.of(center(5L, 2L)));
        assertThatThrownBy(() -> service.update(5L,
                new CostCenterDto.UpdateCostCenterRequest("Retail Ops", 5L, true, 2L)))
                .isInstanceOf(AccountingExceptions.SelfParent.class);
        verify(repository, never()).updateCostCenter(any(), any());
    }

    @Test
    void updateReturnsConflictWhenVersionStale() {
        when(repository.findCostCenter(5L, 42L)).thenReturn(Optional.of(center(5L, 2L)));
        when(repository.updateCostCenter(any(), eq(1L))).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(5L,
                new CostCenterDto.UpdateCostCenterRequest("Retail Ops", null, true, 1L)))
                .isInstanceOf(AccountingExceptions.VersionConflict.class);
        verify(audit, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void deleteRejectsCostCenterUsedByJournalLines() {
        when(repository.findCostCenter(5L, 42L)).thenReturn(Optional.of(center(5L, 0L)));
        when(repository.hasJournalLines(5L, 42L)).thenReturn(true);
        assertThatThrownBy(() -> service.delete(5L))
                .isInstanceOf(AccountingExceptions.InUse.class)
                .hasMessageContaining("journal lines");
        verify(repository, never()).deleteCostCenter(any(), any());
    }

    @Test
    void deleteRemovesUnreferencedCostCenter() {
        when(repository.findCostCenter(5L, 42L)).thenReturn(Optional.of(center(5L, 0L)));
        when(repository.hasJournalLines(5L, 42L)).thenReturn(false);
        when(repository.deleteCostCenter(5L, 42L)).thenReturn(true);
        service.delete(5L);
        verify(audit).write(eq(42L), eq(7L), eq("COST_CENTER"), eq(5L), eq("DELETE"), anyString(), isNull());
    }

    @Test
    void reportTotalsPostedLinesByAccount() {
        when(repository.findCostCenter(5L, 42L)).thenReturn(Optional.of(center(5L, 0L)));
        when(repository.costCenterReport(eq(42L), eq(5L), eq(LocalDate.of(2026, 4, 1)),
                eq(LocalDate.of(2026, 4, 30)))).thenReturn(List.of(
                new CostCenterReportRow(10L, "SALES", "Sales", new BigDecimal("120.50"), BigDecimal.ZERO),
                new CostCenterReportRow(11L, "RENT", "Rent", BigDecimal.ZERO, new BigDecimal("60.25"))));

        var report = service.report(5L, LocalDate.of(2026, 4, 1), LocalDate.of(2026, 4, 30));

        assertThat(report.lines()).hasSize(2);
        assertThat(report.lines().get(0).accountCode()).isEqualTo("SALES");
        assertThat(report.totalDebit()).isEqualByComparingTo("120.50");
        assertThat(report.totalCredit()).isEqualByComparingTo("60.25");
    }
}
