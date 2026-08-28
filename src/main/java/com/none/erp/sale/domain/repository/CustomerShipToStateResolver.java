package com.none.erp.sale.domain.repository;

import java.util.Optional;

/**
 * Domain port that resolves the customer's ship-to (place-of-supply) GST state code for a sale,
 * server-side and org-scoped. This keeps the sale module decoupled from the customer module: the
 * concrete adapter lives in infrastructure and bridges to the customer address data.
 *
 * <p>Under GST the place of supply for goods is the ship-to location, which determines whether a
 * supply is intra-state (CGST/SGST) or inter-state (IGST). Sourcing it here, rather than trusting
 * client input, is what makes the tax computation authoritative for inter-state sales.
 */
@FunctionalInterface
public interface CustomerShipToStateResolver {

    /**
     * Resolves the ship-to state code for the given customer within the organization.
     *
     * @param organizationId the tenant that owns the sale and customer
     * @param customerId      the sale's customer id; may be {@code null} for a walk-in/anonymous sale
     * @return the customer's ship-to state code, or empty when no customer is attached or the
     *         customer has no address with a state code (e.g. a walk-in counter sale)
     */
    Optional<String> resolveShipToState(Long organizationId, Long customerId);
}
