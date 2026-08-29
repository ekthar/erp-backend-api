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

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {
    @Mock CustomerRepository repository;
    @Mock AuditLogWriter auditLogWriter;
    @Mock com.none.erp.outbox.application.OutboxEventAppender outboxEventAppender;
    private CustomerService service;

    @BeforeEach void setUp() { CurrentUserContext.set(7L, 42L); service = new CustomerService(repository, auditLogWriter, new ObjectMapper().registerModule(new JavaTimeModule()), outboxEventAppender); }
    @AfterEach void tearDown() { CurrentUserContext.clear(); }

    @Test
    void createsTenantScopedCustomerWithNormalizedCode() {
        when(repository.codeExists(42L, "ACME", null)).thenReturn(false);
        when(repository.groupExists(42L, 3L)).thenReturn(true);
        Customer saved = customer(10L, "ACME", 0L);
        when(repository.create(any(Customer.class))).thenReturn(saved);

        CustomerDto.CustomerResponse response = service.create(new CustomerDto.CreateCustomerRequest(" acme ", "Acme Legal", "Acme", null, "999", "a@b.com", 3L, new BigDecimal("1000.00"), 30));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.code()).isEqualTo("ACME");
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("CUSTOMER"), eq(10L), eq("CREATE"), isNull(), anyString());
    }

    @Test
    void rejectsUpdateWhenVersionWasChanged() {
        Customer existing = customer(10L, "ACME", 2L);
        when(repository.findById(42L, 10L)).thenReturn(Optional.of(existing));
        when(repository.update(any(Customer.class), eq(1L))).thenReturn(Optional.empty());

        var request = new CustomerDto.UpdateCustomerRequest("Acme Legal", "Acme", null, null, null, null, new BigDecimal("10.00"), 0, true, 1L);
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.update(10L, request)).isInstanceOf(RuntimeException.class).hasMessageContaining("changed");
    }

    @Test
    void updatesDefaultAddressWithVersion() {
        Customer customer = customer(10L, "ACME", 0L);
        CustomerAddress existing = address(20L, false, 1L);
        CustomerAddress saved = address(20L, true, 2L);
        when(repository.findById(42L, 10L)).thenReturn(Optional.of(customer));
        when(repository.findAddress(42L, 10L, 20L)).thenReturn(Optional.of(existing));
        when(repository.updateAddress(eq(42L), any(CustomerAddress.class), eq(1L))).thenReturn(Optional.of(saved));

        var request = new CustomerDto.UpdateAddressRequest("SHIPPING", "1 Main", null, "City", "State", null, "12345", "IN", true, 1L);
        assertThat(service.updateAddress(10L, 20L, request).isDefault()).isTrue();
        verify(repository).updateAddress(eq(42L), any(CustomerAddress.class), eq(1L));
    }

    private Customer customer(Long id, String code, Long version) { OffsetDateTime now = OffsetDateTime.now(); return new Customer(id, 42L, code, "Legal", "Display", null, null, null, null, new BigDecimal("100.00"), 0, true, version, now, now, 1L, null, List.of()); }
    private CustomerAddress address(Long id, boolean isDefault, Long version) { OffsetDateTime now = OffsetDateTime.now(); return new CustomerAddress(id, 10L, "BILLING", "1 Main", null, "City", "State", null, "12345", "IN", isDefault, version, now, now); }
}
