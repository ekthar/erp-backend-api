package com.none.erp.customer.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.domain.model.Customer;
import com.none.erp.customer.domain.model.CustomerAddress;
import com.none.erp.customer.domain.repository.CustomerRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerAddressServiceTest {

    @Mock
    CustomerRepository repository;

    @Mock
    AuditLogWriter auditLogWriter;

    private CustomerAddressService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new CustomerAddressService(repository, auditLogWriter,
                new ObjectMapper().registerModule(new JavaTimeModule()));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void updatesDefaultAddressWithVersion() {
        Customer customer = customer(10L, "ACME", 0L);
        CustomerAddress existing = address(20L, false, 1L);
        CustomerAddress saved = address(20L, true, 2L);
        when(repository.findById(42L, 10L)).thenReturn(Optional.of(customer));
        when(repository.findAddress(42L, 10L, 20L)).thenReturn(Optional.of(existing));
        when(repository.updateAddress(eq(42L), any(CustomerAddress.class), eq(1L))).thenReturn(Optional.of(saved));

        var request = new CustomerDto.UpdateAddressRequest("SHIPPING", "1 Main", null, "City", "State", null,
                "12345", "IN", null, true, 1L);

        assertThat(service.updateAddress(10L, 20L, request).isDefault()).isTrue();
        verify(repository).updateAddress(eq(42L), any(CustomerAddress.class), eq(1L));
    }

    private Customer customer(Long id, String code, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Customer(id, 42L, code, "Legal", "Display", null, null, null, null,
                java.math.BigDecimal.ZERO, 0, "B2C", false, null, false,
                true, version, now, now, 1L, null, java.util.List.of());
    }

    private CustomerAddress address(Long id, boolean isDefault, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new CustomerAddress(id, 10L, "BILLING", "1 Main", null, "City", "State", null, "12345", "IN",
                null, isDefault, version, now, now);
    }
}
