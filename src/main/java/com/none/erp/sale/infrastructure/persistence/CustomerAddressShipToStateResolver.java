package com.none.erp.sale.infrastructure.persistence;

import com.none.erp.customer.domain.model.CustomerAddress;
import com.none.erp.customer.domain.repository.CustomerRepository;
import com.none.erp.sale.domain.repository.CustomerShipToStateResolver;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Infrastructure adapter that sources the customer's ship-to GST state code from the customer's
 * addresses via {@link CustomerRepository}, org-scoped. It is the concrete bridge behind the
 * sale-module {@link CustomerShipToStateResolver} port so the sale application layer stays free of
 * any direct dependency on the customer module's internals.
 *
 * <p>Selection rule: prefer the customer's default address, then the first address that carries a
 * non-blank state code. When no customer is attached (walk-in sale) or none of the addresses has a
 * state code, this returns empty and the caller falls back to the intra-state assumption.
 */
@Component
public class CustomerAddressShipToStateResolver implements CustomerShipToStateResolver {

    private final CustomerRepository customerRepository;

    public CustomerAddressShipToStateResolver(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Override
    public Optional<String> resolveShipToState(Long organizationId, Long customerId) {
        if (customerId == null) {
            return Optional.empty();
        }
        List<CustomerAddress> addresses = customerRepository.findAddresses(organizationId, customerId);
        return addresses.stream()
                .filter(address -> address.stateCode() != null && !address.stateCode().isBlank())
                // Default address wins; otherwise fall back to the first address with a state code.
                .min(Comparator.comparing((CustomerAddress a) -> a.isDefault() ? 0 : 1))
                .map(address -> address.stateCode().trim());
    }
}
