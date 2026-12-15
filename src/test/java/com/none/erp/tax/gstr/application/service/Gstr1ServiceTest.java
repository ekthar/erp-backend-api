package com.none.erp.tax.gstr.application.service;

import com.none.erp.tax.gstr.application.dto.GstrDto;
import com.none.erp.tax.gstr.domain.repository.GstrSourceRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Gstr1ServiceTest {

    private static final Long ORG = 42L;
    private static final LocalDate FROM = LocalDate.of(2026, 8, 1);
    private static final LocalDate TO = LocalDate.of(2026, 8, 31);

    @Mock
    private GstrSourceRepository sourceRepository;

    private Gstr1Service service;

    @BeforeEach
    void setUp() {
        service = new Gstr1Service(sourceRepository);
    }

    @Test
    void aggregatesB2bInvoicesRateWiseFromTaxDocumentRows() {
        when(sourceRepository.findB2bRateRows(ORG, FROM, TO)).thenReturn(List.of(
                new GstrSourceRepository.B2bRateRow(1L, "INV/2026/001", "27AAAAA0000A1Z5",
                        null, LocalDate.of(2026, 8, 5), new BigDecimal("18.00"),
                        new BigDecimal("1000"), new BigDecimal("90"), new BigDecimal("90"),
                        BigDecimal.ZERO, BigDecimal.ZERO),
                new GstrSourceRepository.B2bRateRow(1L, "INV/2026/001", "27AAAAA0000A1Z5",
                        null, LocalDate.of(2026, 8, 5), new BigDecimal("5.00"),
                        new BigDecimal("200"), BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("10"), BigDecimal.ZERO)));
        stubB2cEmpty();

        GstrDto.Gstr1Response response = service.export(ORG, 8, 2026);

        assertThat(response.b2b()).hasSize(1);
        GstrDto.B2bInvoice invoice = response.b2b().get(0);
        assertThat(invoice.buyerGstin()).isEqualTo("27AAAAA0000A1Z5");
        assertThat(invoice.invoiceNumber()).isEqualTo("INV/2026/001");
        assertThat(invoice.invoiceDate()).isEqualTo(LocalDate.of(2026, 8, 5));
        // POS not persisted on the document -> derived from the GSTIN prefix
        assertThat(invoice.placeOfSupply()).isEqualTo("27");
        assertThat(invoice.reverseCharge()).isEqualTo("N");
        // invoice value = taxable + all tax heads across both rate rows
        assertThat(invoice.invoiceValue()).isEqualByComparingTo("1390.00");
        assertThat(invoice.rates()).hasSize(2);
        assertThat(invoice.rates().get(0).rate()).isEqualByComparingTo("18.00");
        assertThat(invoice.rates().get(0).taxableValue()).isEqualByComparingTo("1000");
        assertThat(invoice.rates().get(0).cgst()).isEqualByComparingTo("90");
        assertThat(invoice.rates().get(0).sgst()).isEqualByComparingTo("90");
        assertThat(invoice.rates().get(1).rate()).isEqualByComparingTo("5.00");
        assertThat(invoice.rates().get(1).igst()).isEqualByComparingTo("10");
    }

    @Test
    void aggregatesB2cOthersPerRateAndStoreState() {
        stubB2bEmpty();
        when(sourceRepository.findOutwardBuckets(ORG, FROM, TO, true)).thenReturn(List.of(
                new GstrSourceRepository.OutwardBucket(1L, new BigDecimal("18.00"),
                        new BigDecimal("5000"), new BigDecimal("450"), new BigDecimal("450"), BigDecimal.ZERO)));
        when(sourceRepository.findStoreStateCodes(ORG)).thenReturn(
                List.of(new GstrSourceRepository.StoreStateRow(1L, "27")));

        GstrDto.Gstr1Response response = service.export(ORG, 8, 2026);

        assertThat(response.b2cLarge()).isEmpty();
        assertThat(response.b2cOthers()).hasSize(1);
        GstrDto.B2cRatePos row = response.b2cOthers().get(0);
        assertThat(row.rate()).isEqualByComparingTo("18.00");
        assertThat(row.placeOfSupply()).isEqualTo("27");
        assertThat(row.taxableValue()).isEqualByComparingTo("5000");
        assertThat(row.cgst()).isEqualByComparingTo("450");
        assertThat(row.sgst()).isEqualByComparingTo("450");
        assertThat(row.igst()).isEqualByComparingTo("0");
    }

    @Test
    void separatesLargeInterStateB2cFromOtherB2c() {
        stubB2bEmpty();
        // One bucket for store 1 rate 18 covering both the large inter-state sale and small sales.
        when(sourceRepository.findOutwardBuckets(ORG, FROM, TO, true)).thenReturn(List.of(
                new GstrSourceRepository.OutwardBucket(1L, new BigDecimal("18.00"),
                        new BigDecimal("105000"), BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("18900"))));
        // The large inter-state sale itself (>2,50,000 invoice value, IGST present).
        when(sourceRepository.findB2cLargeRows(ORG, FROM, TO, Gstr1Service.LARGE_INVOICE_THRESHOLD))
                .thenReturn(List.of(new GstrSourceRepository.B2cLargeRow(1L, "S-LARGE",
                        new BigDecimal("118000"), new BigDecimal("18.00"),
                        new BigDecimal("100000"), BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("18000"))));
        when(sourceRepository.findStoreStateCodes(ORG)).thenReturn(
                List.of(new GstrSourceRepository.StoreStateRow(1L, "27")));

        GstrDto.Gstr1Response response = service.export(ORG, 8, 2026);

        assertThat(response.b2cLarge()).hasSize(1);
        GstrDto.B2cRatePos large = response.b2cLarge().get(0);
        assertThat(large.rate()).isEqualByComparingTo("18.00");
        assertThat(large.placeOfSupply()).isNull(); // ship-to state not persisted, documented
        assertThat(large.taxableValue()).isEqualByComparingTo("100000");
        assertThat(large.igst()).isEqualByComparingTo("18000");

        // small B2C remainder after subtracting the large sale
        assertThat(response.b2cOthers()).hasSize(1);
        GstrDto.B2cRatePos small = response.b2cOthers().get(0);
        assertThat(small.placeOfSupply()).isEqualTo("27");
        assertThat(small.taxableValue()).isEqualByComparingTo("5000");
        assertThat(small.igst()).isEqualByComparingTo("900");
    }

    @Test
    void splitsCreditAndDebitNotesByDocumentType() {
        stubB2bEmpty();
        stubB2cEmpty();
        when(sourceRepository.findCdnRateRows(ORG, FROM, TO)).thenReturn(List.of(
                new GstrSourceRepository.CdnRateRow(7L, "CREDIT_NOTE", "CN-1", "27AAAAA0000A1Z5",
                        "27", LocalDate.of(2026, 8, 9), new BigDecimal("18.00"),
                        new BigDecimal("100"), new BigDecimal("9"), new BigDecimal("9"),
                        BigDecimal.ZERO, BigDecimal.ZERO),
                new GstrSourceRepository.CdnRateRow(8L, "DEBIT_NOTE", "DN-1", "27AAAAA0000A1Z5",
                        "27", LocalDate.of(2026, 8, 11), new BigDecimal("18.00"),
                        new BigDecimal("50"), new BigDecimal("4.50"), new BigDecimal("4.50"),
                        BigDecimal.ZERO, BigDecimal.ZERO)));

        GstrDto.Gstr1Response response = service.export(ORG, 8, 2026);

        assertThat(response.cdnr()).hasSize(1);
        assertThat(response.cdnr().get(0).noteNumber()).isEqualTo("CN-1");
        assertThat(response.cdnr().get(0).noteValue()).isEqualByComparingTo("118.00");
        assertThat(response.dbnr()).hasSize(1);
        assertThat(response.dbnr().get(0).noteNumber()).isEqualTo("DN-1");
        assertThat(response.dbnr().get(0).noteValue()).isEqualByComparingTo("59.00");
    }

    @Test
    void documentsIssuedCarriesCountsAndSeries() {
        stubB2bEmpty();
        stubB2cEmpty();
        when(sourceRepository.countTaxDocuments(ORG, FROM, TO)).thenReturn(3L);
        when(sourceRepository.countSales(ORG, FROM, TO)).thenReturn(120L);
        when(sourceRepository.findDocumentSeries(ORG, "2026-2027")).thenReturn(List.of(
                new GstrSourceRepository.DocumentSeriesRow(1L, 5L, "2026-2027",
                        "INV/{FY}/{STORE}/{REGISTER}/{SEQUENCE}", 41L)));

        GstrDto.Gstr1Response response = service.export(ORG, 8, 2026);

        assertThat(response.documentsIssued().taxInvoicesInPeriod()).isEqualTo(3);
        assertThat(response.documentsIssued().salesInPeriod()).isEqualTo(120);
        assertThat(response.documentsIssued().invoiceSeries()).hasSize(1);
        assertThat(response.documentsIssued().invoiceSeries().get(0).sequencesIssued()).isEqualTo(41L);
        assertThat(response.notes()).anySatisfy(note ->
                assertThat(note).contains("FY-cumulative"));
    }

    // ------------------------------------------------------------------ stubs

    private void stubB2bEmpty() {
        when(sourceRepository.findB2bRateRows(ORG, FROM, TO)).thenReturn(List.of());
    }

    private void stubB2cEmpty() {
        lenient().when(sourceRepository.findOutwardBuckets(ORG, FROM, TO, true)).thenReturn(List.of());
        lenient().when(sourceRepository.findB2cLargeRows(ORG, FROM, TO,
                Gstr1Service.LARGE_INVOICE_THRESHOLD)).thenReturn(List.of());
        lenient().when(sourceRepository.findStoreStateCodes(ORG)).thenReturn(List.of());
    }
}
