package com.none.erp.sale.infrastructure.persistence;

import com.none.erp.customer.domain.model.CustomerAddress;
import com.none.erp.customer.domain.repository.CustomerRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerAddressShipToStateResolverTest {

    private static final Long ORG = 42L;
    private static final Long CUSTOMER = 55L;

    @Mock private CustomerRepository customerRepository;

    private CustomerAddressShipToStateResolver resolver() {
        return new CustomerAddressShipToStateResolver(customerRepository);
    }

    private CustomerAddress address(Long id, String stateCode, boolean isDefault) {
        OffsetDateTime now = OffsetDateTime.now();
        return new CustomerAddress(id, CUSTOMER, "BILLING", "L1", "L2", "City",
                "State", stateCode, "560001", "IN", null, isDefault, 0L, now, now);
    }

    @Test
    void returnsEmptyForWalkInSaleWithNullCustomer() {
        assertThat(resolver().resolveShipToState(ORG, null)).isEmpty();
        verifyNoInteractions(customerRepository);
    }

    @Test
    void returnsEmptyWhenCustomerHasNoAddressWithStateCode() {
        when(customerRepository.findAddresses(ORG, CUSTOMER))
                .thenReturn(List.of(address(1L, null, true), address(2L, "  ", false)));
        assertThat(resolver().resolveShipToState(ORG, CUSTOMER)).isEmpty();
    }

    @Test
    void prefersDefaultAddressStateCode() {
        when(customerRepository.findAddresses(ORG, CUSTOMER))
                .thenReturn(List.of(address(1L, "27", false), address(2L, "29", true)));
        assertThat(resolver().resolveShipToState(ORG, CUSTOMER)).contains("29");
    }

    @Test
    void fallsBackToFirstAddressWithStateCodeWhenNoDefault() {
        when(customerRepository.findAddresses(ORG, CUSTOMER))
                .thenReturn(List.of(address(1L, null, false), address(2L, " 27 ", false)));
        assertThat(resolver().resolveShipToState(ORG, CUSTOMER)).contains("27");
    }
}
