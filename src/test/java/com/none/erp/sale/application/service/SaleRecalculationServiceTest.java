package com.none.erp.sale.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleTax;
import com.none.erp.sale.domain.repository.SaleRepository;
import com.none.erp.sale.domain.repository.SaleTaxRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.tax.application.service.GstCalculator;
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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SaleRecalculationServiceTest {

    private static final Long ORG = 42L;
    private static final Long USER = 7L;
    private static final Long SALE_ID = 100L;

    @Mock private SaleRepository saleRepository;
    @Mock private SaleTaxRepository saleTaxRepository;
    @Mock private AuditLogWriter auditLogWriter;

    private SaleRecalculationService service;

    @BeforeEach
    void setUp() {
        SaleCalculator saleCalculator = new SaleCalculator(new GstCalculator());
        // Resolver derives an intra-state 18% GST context server-side, ignoring any client tax values.
        SaleTaxContextResolver resolver = (organizationId, sale) -> new SaleCalculator.Input(
                "29", "29", false,
                List.of(new SaleCalculator.LineInput(
                        1, new BigDecimal("1"), new BigDecimal("100.00"),
                        new BigDecimal("0.00"), new BigDecimal("0.00"),
                        new BigDecimal("18.00"), null)));
        service = new SaleRecalculationService(saleRepository, saleTaxRepository, saleCalculator,
                resolver, auditLogWriter, new ObjectMapper().findAndRegisterModules());
        CurrentUserContext.set(USER, ORG);
    }

    @AfterEach
    void clear() {
        CurrentUserContext.clear();
    }

    private Sale sale(String status, long version) {
        return new Sale(SALE_ID, ORG, 1L, 1L, 1L, "SL-1", "POS", status, null, null,
                LocalDate.now(), OffsetDateTime.now(),
                new BigDecimal("0.00"), new BigDecimal("0.00"), new BigDecimal("0.00"),
                new BigDecimal("0.00"), new BigDecimal("0.00"), "INR", null, "idem", version,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of());
    }

    @Test
    void recalculateReturnsServerValuesForDraft() {
        when(saleRepository.findById(SALE_ID, ORG)).thenReturn(Optional.of(sale("DRAFT", 0L)));

        SaleCalculator.Result result = service.recalculate(SALE_ID);

        // Server derives 18% intra-state tax regardless of the (untrusted) client-side stored values.
        assertThat(result.totals().tax()).isEqualByComparingTo("18.00");
        assertThat(result.totals().grandTotal()).isEqualByComparingTo("118.00");
        verify(saleTaxRepository, never()).replaceAll(any(), any(), any());
    }

    @Test
    void recalculateAndPersistUpdatesDraftWithVersionCheckAndAudit() {
        when(saleRepository.findById(SALE_ID, ORG)).thenReturn(Optional.of(sale("DRAFT", 3L)));
        when(saleRepository.updateTotals(eq(SALE_ID), eq(ORG), any(), any(), any(), any(), eq(3L), any()))
                .thenReturn(Optional.of(sale("DRAFT", 4L)));

        SaleCalculator.Result result = service.recalculateAndPersist(SALE_ID, 3L);

        assertThat(result.totals().tax()).isEqualByComparingTo("18.00");

        ArgumentCaptor<BigDecimal> tax = ArgumentCaptor.forClass(BigDecimal.class);
        verify(saleRepository).updateTotals(eq(SALE_ID), eq(ORG),
                eq(new BigDecimal("100.00")), eq(new BigDecimal("0.00")),
                tax.capture(), eq(new BigDecimal("118.00")), eq(3L), any());
        assertThat(tax.getValue()).isEqualByComparingTo("18.00");

        ArgumentCaptor<List<SaleTax>> snapshots = ArgumentCaptor.forClass(List.class);
        verify(saleTaxRepository).replaceAll(eq(SALE_ID), eq(ORG), snapshots.capture());
        assertThat(snapshots.getValue()).extracting(SaleTax::taxComponent).containsExactly("CGST", "SGST");

        verify(auditLogWriter).write(eq(ORG), eq(USER), eq("SALE"), eq(SALE_ID),
                eq("RECALCULATE"), any(), any());
    }

    @Test
    void recalculatedServerValuesDifferFromBadClientValues() {
        // The stored (client-trusted) tax on the sale was 0.00; the server derives 18.00.
        Sale badClientSale = sale("DRAFT", 0L);
        when(saleRepository.findById(SALE_ID, ORG)).thenReturn(Optional.of(badClientSale));

        SaleCalculator.Result result = service.recalculate(SALE_ID);

        assertThat(badClientSale.getTaxAmount()).isEqualByComparingTo("0.00");
        assertThat(result.totals().tax()).isEqualByComparingTo("18.00");
        assertThat(result.totals().tax()).isNotEqualByComparingTo(badClientSale.getTaxAmount());
    }

    @Test
    void refusesRecalculateAndPersistForNonDraft() {
        when(saleRepository.findById(SALE_ID, ORG)).thenReturn(Optional.of(sale("COMPLETED", 5L)));

        assertThatThrownBy(() -> service.recalculateAndPersist(SALE_ID, 5L))
                .isInstanceOf(SaleExceptions.InvalidState.class);

        verify(saleRepository, never()).updateTotals(any(), any(), any(), any(), any(), any(), any(), any());
        verifyNoInteractions(saleTaxRepository, auditLogWriter);
    }

    @Test
    void refusesRecalculateForNonDraft() {
        when(saleRepository.findById(SALE_ID, ORG)).thenReturn(Optional.of(sale("VOIDED", 2L)));

        assertThatThrownBy(() -> service.recalculate(SALE_ID))
                .isInstanceOf(SaleExceptions.InvalidState.class);
    }

    @Test
    void throwsNotFoundWhenSaleMissing() {
        when(saleRepository.findById(SALE_ID, ORG)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recalculate(SALE_ID))
                .isInstanceOf(SaleExceptions.NotFound.class);
    }

    @Test
    void throwsVersionConflictWhenUpdateFails() {
        when(saleRepository.findById(SALE_ID, ORG)).thenReturn(Optional.of(sale("DRAFT", 3L)));
        when(saleRepository.updateTotals(eq(SALE_ID), eq(ORG), any(), any(), any(), any(), eq(9L), any()))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.recalculateAndPersist(SALE_ID, 9L))
                .isInstanceOf(SaleExceptions.VersionConflict.class);

        verify(saleTaxRepository, never()).replaceAll(any(), any(), any());
    }
}
