package com.none.erp.sale.application.service;

import com.none.erp.sale.domain.exception.SaleExceptions;
import com.none.erp.sale.domain.model.Sale;
import com.none.erp.sale.domain.model.SaleLine;
import com.none.erp.sale.domain.repository.CustomerShipToStateResolver;
import com.none.erp.sale.domain.repository.SalePriceRepository;
import com.none.erp.tax.domain.repository.EffectiveTaxRateRepository;
import com.none.erp.tax.domain.repository.TaxRegistrationRepository;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Repository-backed {@link SaleTaxContextResolver} that sources the authoritative
 * server-side tax context for a sale. It resolves:
 * <ul>
 *   <li>the registration state from {@link TaxRegistrationRepository} for the sale's store,</li>
 *   <li>the place-of-supply state from the sale's customer ship-to address via
 *       {@link CustomerShipToStateResolver}; this is what makes inter-state supplies produce
 *       IGST instead of being silently taxed as intra-state, and</li>
 *   <li>per-line GST/cess rates from {@link EffectiveTaxRateRepository} as of the sale's
 *       business date via the product -> tax_category linkage.</li>
 * </ul>
 *
 * <p>It fails closed with a {@link SaleExceptions} when the registration state or any
 * line's rate cannot be resolved server-side, so client-supplied tax is never trusted.
 * Being present as a {@link Component}, it replaces the fail-closed default bean.
 */
@Component
public class DefaultSaleTaxContextResolver implements SaleTaxContextResolver {

    private final TaxRegistrationRepository taxRegistrationRepository;
    private final EffectiveTaxRateRepository effectiveTaxRateRepository;
    private final CustomerShipToStateResolver customerShipToStateResolver;
    private final SalePriceRepository salePriceRepository;

    public DefaultSaleTaxContextResolver(TaxRegistrationRepository taxRegistrationRepository,
                                         EffectiveTaxRateRepository effectiveTaxRateRepository,
                                         CustomerShipToStateResolver customerShipToStateResolver,
                                         SalePriceRepository salePriceRepository) {
        this.taxRegistrationRepository = taxRegistrationRepository;
        this.effectiveTaxRateRepository = effectiveTaxRateRepository;
        this.customerShipToStateResolver = customerShipToStateResolver;
        this.salePriceRepository = salePriceRepository;
    }

    @Override
    public SaleCalculator.Input resolve(Long organizationId, Sale sale) {
        String registrationState = resolveRegistrationState(organizationId, sale.getStoreId());
        String placeOfSupplyState = resolvePlaceOfSupplyState(organizationId, sale, registrationState);
        LocalDate asOf = sale.getBusinessDate();
        boolean taxInclusive = resolveTaxInclusive(organizationId, sale);
        List<SaleCalculator.LineInput> lines = resolveLines(organizationId, sale, asOf);
        return new SaleCalculator.Input(registrationState, placeOfSupplyState, taxInclusive, lines);
    }

    /**
     * Resolves tax inclusivity from the sale's register default price list (backed by the
     * {@code price_lists.tax_inclusive} column). GST-inclusive price lists carry the tax
     * inside the unit price, so the calculator must extract it rather than stack it on top;
     * when no price list applies the historical tax-exclusive behavior is preserved.
     */
    private boolean resolveTaxInclusive(Long organizationId, Sale sale) {
        return salePriceRepository.isTaxInclusive(organizationId, sale.getStoreId(), sale.getRegisterId());
    }

    private String resolveRegistrationState(Long organizationId, Long storeId) {
        return taxRegistrationRepository.findActiveStateCodeByStore(organizationId, storeId)
                .filter(state -> !state.isBlank())
                .orElseThrow(() -> new SaleExceptions.Conflict(
                        "No active GST registration state is configured for store " + storeId));
    }

    /**
     * Resolves the place-of-supply state server-side. It uses the sale customer's ship-to state
     * code when one is available, so a genuine inter-state supply (ship-to state != registration
     * state) is taxed as IGST rather than CGST/SGST.
     *
     * <p>When the sale has no customer, or the customer has no address carrying a state code (a
     * walk-in/anonymous counter sale), there is no ship-to location to source, so we fall back to
     * the store's registration state. That fallback is an EXPLICIT intra-state assumption for
     * over-the-counter sales, not a silent default: any customer that does carry a ship-to state
     * drives the intra/inter-state decision from real data.
     */
    private String resolvePlaceOfSupplyState(Long organizationId, Sale sale, String registrationState) {
        return customerShipToStateResolver.resolveShipToState(organizationId, sale.getCustomerId())
                .filter(state -> !state.isBlank())
                .map(String::trim)
                .orElse(registrationState);
    }

    private List<SaleCalculator.LineInput> resolveLines(Long organizationId, Sale sale, LocalDate asOf) {
        List<SaleCalculator.LineInput> lines = new ArrayList<>();
        for (SaleLine line : sale.getLines()) {
            lines.add(resolveLine(organizationId, line, asOf));
        }
        return lines;
    }

    private SaleCalculator.LineInput resolveLine(Long organizationId, SaleLine line, LocalDate asOf) {
        EffectiveTaxRateRepository.EffectiveGstRate rate = effectiveTaxRateRepository
                .findEffectiveRate(organizationId, line.getProductId(), asOf)
                .orElseThrow(() -> new SaleExceptions.InvalidLine(
                        "GST rate could not be resolved server-side for product " + line.getProductId()
                                + " on line " + line.getLineNo()));
        return new SaleCalculator.LineInput(
                line.getLineNo(),
                line.getQuantity(),
                line.getUnitPrice(),
                line.getDiscountAmount(),
                line.getCostAmount(),
                rate.gstRate(),
                rate.cessRate());
    }
}
