package com.none.erp.sale.application.service;

import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.repository.CustomerShipToStateResolver;
import com.none.erp.tax.domain.repository.EffectiveTaxRateRepository;
import com.none.erp.tax.domain.repository.TaxRegistrationRepository;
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
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class DefaultSaleTaxContextResolverTest {

    private static final Long ORG = 42L;
    private static final Long STORE = 100L;
    private static final Long PRODUCT = 30L;
    private static final Long CUSTOMER = 55L;
    private static final LocalDate BUSINESS_DATE = LocalDate.of(2026, 8, 22);

    @Mock private TaxRegistrationRepository taxRegistrationRepository;
    @Mock private EffectiveTaxRateRepository effectiveTaxRateRepository;
    @Mock private CustomerShipToStateResolver customerShipToStateResolver;
    @Mock private com.none.erp.sale.domain.repository.SalePriceRepository salePriceRepository;

    private DefaultSaleTaxContextResolver resolver() {
        return new DefaultSaleTaxContextResolver(
                taxRegistrationRepository, effectiveTaxRateRepository, customerShipToStateResolver,
                salePriceRepository);
    }

    private Sale saleWithLine() {
        return saleWithLine(null);
    }

    private Sale saleWithLine(Long customerId) {
        SaleLine line = new SaleLine(1L, 90L, 1, PRODUCT, null, null, 40L, "890",
                new BigDecimal("2"), BigDecimal.ZERO, new BigDecimal("50.00"),
                new BigDecimal("100.00"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, OffsetDateTime.now());
        return new Sale(90L, ORG, STORE, 10L, 20L, "SL-1", "REGULAR", "DRAFT", customerId, 7L,
                BUSINESS_DATE, OffsetDateTime.now(), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO,
                BigDecimal.ZERO, BigDecimal.ZERO, "INR", null, "k", 0L,
                OffsetDateTime.now(), OffsetDateTime.now(), List.of(line));
    }

    @Test
    void resolvesRegistrationStateAndPerLineRatesAsIntraStateSupply() {
        when(taxRegistrationRepository.findActiveStateCodeByStore(ORG, STORE)).thenReturn(Optional.of("29"));
        when(effectiveTaxRateRepository.findEffectiveRate(ORG, PRODUCT, BUSINESS_DATE))
                .thenReturn(Optional.of(new EffectiveTaxRateRepository.EffectiveGstRate(
                        new BigDecimal("18.0000"), new BigDecimal("0.0000"))));

        SaleCalculator.Input input = resolver().resolve(ORG, saleWithLine());

        assertThat(input.registrationState()).isEqualTo("29");
        assertThat(input.placeOfSupplyState()).isEqualTo("29");
        assertThat(input.taxInclusive()).isFalse();
        assertThat(input.lines()).singleElement().satisfies(line -> {
            assertThat(line.lineNo()).isEqualTo(1);
            assertThat(line.gstRate()).isEqualByComparingTo("18.0000");
            assertThat(line.cessRate()).isEqualByComparingTo("0.0000");
            assertThat(line.quantity()).isEqualByComparingTo("2");
            assertThat(line.unitPrice()).isEqualByComparingTo("50.00");
        });
    }

    @Test
    void usesCustomerShipToStateForInterStateSupplyProducingDifferentPlaceOfSupply() {
        when(taxRegistrationRepository.findActiveStateCodeByStore(ORG, STORE)).thenReturn(Optional.of("29"));
        when(customerShipToStateResolver.resolveShipToState(ORG, CUSTOMER)).thenReturn(Optional.of("27"));
        when(effectiveTaxRateRepository.findEffectiveRate(ORG, PRODUCT, BUSINESS_DATE))
                .thenReturn(Optional.of(new EffectiveTaxRateRepository.EffectiveGstRate(
                        new BigDecimal("18.0000"), new BigDecimal("0.0000"))));

        SaleCalculator.Input input = resolver().resolve(ORG, saleWithLine(CUSTOMER));

        assertThat(input.registrationState()).isEqualTo("29");
        // Ship-to state (27) differs from registration state (29) => inter-state => IGST branch.
        assertThat(input.placeOfSupplyState()).isEqualTo("27");
    }

    @Test
    void usesCustomerShipToStateForIntraStateSupplyWhenStatesMatch() {
        when(taxRegistrationRepository.findActiveStateCodeByStore(ORG, STORE)).thenReturn(Optional.of("29"));
        when(customerShipToStateResolver.resolveShipToState(ORG, CUSTOMER)).thenReturn(Optional.of(" 29 "));
        when(effectiveTaxRateRepository.findEffectiveRate(ORG, PRODUCT, BUSINESS_DATE))
                .thenReturn(Optional.of(new EffectiveTaxRateRepository.EffectiveGstRate(
                        new BigDecimal("18.0000"), new BigDecimal("0.0000"))));

        SaleCalculator.Input input = resolver().resolve(ORG, saleWithLine(CUSTOMER));

        assertThat(input.placeOfSupplyState()).isEqualTo("29");
    }

    @Test
    void fallsBackToRegistrationStateForWalkInSaleWithoutShipToState() {
        when(taxRegistrationRepository.findActiveStateCodeByStore(ORG, STORE)).thenReturn(Optional.of("29"));
        when(customerShipToStateResolver.resolveShipToState(ORG, CUSTOMER)).thenReturn(Optional.empty());
        when(effectiveTaxRateRepository.findEffectiveRate(ORG, PRODUCT, BUSINESS_DATE))
                .thenReturn(Optional.of(new EffectiveTaxRateRepository.EffectiveGstRate(
                        new BigDecimal("18.0000"), new BigDecimal("0.0000"))));

        SaleCalculator.Input input = resolver().resolve(ORG, saleWithLine(CUSTOMER));

        // No ship-to state resolvable => explicit intra-state assumption => place-of-supply == registration.
        assertThat(input.placeOfSupplyState()).isEqualTo("29");
    }

    @Test
    void failsClosedWhenRegistrationStateMissing() {
        when(taxRegistrationRepository.findActiveStateCodeByStore(ORG, STORE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver().resolve(ORG, saleWithLine()))
                .isInstanceOf(SaleExceptions.Conflict.class)
                .hasMessageContaining("GST registration state");
    }

    @Test
    void failsClosedWhenLineRateCannotBeResolved() {
        when(taxRegistrationRepository.findActiveStateCodeByStore(ORG, STORE)).thenReturn(Optional.of("29"));
        when(effectiveTaxRateRepository.findEffectiveRate(ORG, PRODUCT, BUSINESS_DATE)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> resolver().resolve(ORG, saleWithLine()))
                .isInstanceOf(SaleExceptions.InvalidLine.class)
                .hasMessageContaining("could not be resolved server-side");
    }

    @Test
    void failsClosedWhenRegistrationStateBlank() {
        lenient().when(effectiveTaxRateRepository.findEffectiveRate(ORG, PRODUCT, BUSINESS_DATE))
                .thenReturn(Optional.of(new EffectiveTaxRateRepository.EffectiveGstRate(
                        new BigDecimal("18.0000"), new BigDecimal("0.0000"))));
        when(taxRegistrationRepository.findActiveStateCodeByStore(ORG, STORE)).thenReturn(Optional.of("  "));

        assertThatThrownBy(() -> resolver().resolve(ORG, saleWithLine()))
                .isInstanceOf(SaleExceptions.Conflict.class);
    }
}
