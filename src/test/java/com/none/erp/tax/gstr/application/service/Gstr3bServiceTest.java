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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class Gstr3bServiceTest {

    private static final Long ORG = 42L;
    private static final LocalDate FROM = LocalDate.of(2026, 8, 1);
    private static final LocalDate TO = LocalDate.of(2026, 8, 31);

    @Mock
    private GstrSourceRepository sourceRepository;

    private Gstr3bService service;

    @BeforeEach
    void setUp() {
        service = new Gstr3bService(sourceRepository);
    }

    @Test
    void computesNetPayableFromOutwardSuppliesAndItc() {
        // Outward supplies: two rate buckets across two stores, aggregated per rate.
        when(sourceRepository.findOutwardBuckets(ORG, FROM, TO, false)).thenReturn(List.of(
                new GstrSourceRepository.OutwardBucket(1L, new BigDecimal("18.00"),
                        new BigDecimal("10000"), new BigDecimal("900"), new BigDecimal("900"),
                        BigDecimal.ZERO),
                new GstrSourceRepository.OutwardBucket(2L, new BigDecimal("18.00"),
                        new BigDecimal("5000"), BigDecimal.ZERO, BigDecimal.ZERO,
                        new BigDecimal("900")),
                new GstrSourceRepository.OutwardBucket(1L, new BigDecimal("5.00"),
                        new BigDecimal("2000"), new BigDecimal("50"), new BigDecimal("50"),
                        BigDecimal.ZERO)));
        // ITC from the purchase-side tax columns.
        when(sourceRepository.findItcTotals(ORG, FROM, TO)).thenReturn(
                new GstrSourceRepository.ItcTotals(2, new BigDecimal("8000"),
                        new BigDecimal("500"), new BigDecimal("400"), new BigDecimal("400"),
                        BigDecimal.ZERO));

        GstrDto.Gstr3bResponse response = service.summary(ORG, 8, 2026);

        // outward by rate: 18 -> 15000 taxable (store 1 + store 2), 5 -> 2000
        assertThat(response.outwardTaxableSupplies()).hasSize(2);
        GstrDto.OutwardRateRow rate18 = response.outwardTaxableSupplies().stream()
                .filter(r -> r.rate().compareTo(new BigDecimal("18")) == 0)
                .findFirst().orElseThrow();
        assertThat(rate18.taxableValue()).isEqualByComparingTo("15000");
        assertThat(rate18.cgst()).isEqualByComparingTo("900");
        assertThat(rate18.sgst()).isEqualByComparingTo("900");
        assertThat(rate18.igst()).isEqualByComparingTo("900");

        assertThat(response.outwardTotals().taxableValue()).isEqualByComparingTo("17000");
        assertThat(response.outwardTotals().totalOutputTax()).isEqualByComparingTo("2800");

        assertThat(response.itcClaimed().invoiceCount()).isEqualTo(2);
        assertThat(response.itcClaimed().igst()).isEqualByComparingTo("500");
        assertThat(response.itcClaimed().cgst()).isEqualByComparingTo("400");
        assertThat(response.itcClaimed().sgst()).isEqualByComparingTo("400");

        // net = output - input per head
        GstrDto.NetPayable net = response.netPayable();
        assertThat(net.outputIgst()).isEqualByComparingTo("900");
        assertThat(net.inputIgst()).isEqualByComparingTo("500");
        assertThat(net.netIgst()).isEqualByComparingTo("400");
        assertThat(net.netCgst()).isEqualByComparingTo("550");
        assertThat(net.netSgst()).isEqualByComparingTo("550");
        assertThat(net.netPayable()).isEqualByComparingTo("1500");
    }

    @Test
    void excessInputCreditYieldsNegativeNetAsCarryForward() {
        when(sourceRepository.findOutwardBuckets(ORG, FROM, TO, false)).thenReturn(List.of(
                new GstrSourceRepository.OutwardBucket(1L, new BigDecimal("18.00"),
                        new BigDecimal("1000"), new BigDecimal("90"), new BigDecimal("90"),
                        BigDecimal.ZERO)));
        when(sourceRepository.findItcTotals(ORG, FROM, TO)).thenReturn(
                new GstrSourceRepository.ItcTotals(1, new BigDecimal("5000"),
                        new BigDecimal("900"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));

        GstrDto.Gstr3bResponse response = service.summary(ORG, 8, 2026);

        assertThat(response.netPayable().netIgst()).isEqualByComparingTo("-900");
        assertThat(response.netPayable().netCgst()).isEqualByComparingTo("90");
        assertThat(response.netPayable().netSgst()).isEqualByComparingTo("90");
        assertThat(response.netPayable().netPayable()).isEqualByComparingTo("-720");
        assertThat(response.notes()).anySatisfy(note ->
                assertThat(note).contains("credit carried forward"));
    }

    @Test
    void emptyPeriodProducesZeroSummary() {
        when(sourceRepository.findOutwardBuckets(ORG, FROM, TO, false)).thenReturn(List.of());
        when(sourceRepository.findItcTotals(ORG, FROM, TO)).thenReturn(
                new GstrSourceRepository.ItcTotals(0, BigDecimal.ZERO, BigDecimal.ZERO,
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));

        GstrDto.Gstr3bResponse response = service.summary(ORG, 8, 2026);

        assertThat(response.outwardTaxableSupplies()).isEmpty();
        assertThat(response.outwardTotals().totalOutputTax()).isEqualByComparingTo("0");
        assertThat(response.netPayable().netPayable()).isEqualByComparingTo("0");
    }
}
