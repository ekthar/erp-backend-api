package com.none.erp.customer.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.customer.application.dto.CustomerDto;
import com.none.erp.customer.domain.model.Customer;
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
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    CustomerRepository repository;

    @Mock
    AuditLogWriter auditLogWriter;

    @Mock
    com.none.erp.outbox.application.OutboxEventAppender outboxEventAppender;

    @Mock
    com.none.erp.shared.infrastructure.audit.SensitiveReadAuditor sensitiveReadAuditor;

    private CustomerService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new CustomerService(repository, auditLogWriter,
                new ObjectMapper().registerModule(new JavaTimeModule()), outboxEventAppender,
                sensitiveReadAuditor);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void createsTenantScopedCustomerWithNormalizedCode() {
        when(repository.codeExists(42L, "ACME", null)).thenReturn(false);
        when(repository.groupExists(42L, 3L)).thenReturn(true);
        Customer saved = customer(10L, "ACME", 0L);
        when(repository.create(any(Customer.class))).thenReturn(saved);

        CustomerDto.CustomerResponse response = service.create(
                new CustomerDto.CreateCustomerRequest(" acme ", "Acme Legal", "Acme", null, "999", "a@b.com",
                        3L, new BigDecimal("1000.00"), 30, "b2b", true, "RT-1", true));

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.code()).isEqualTo("ACME");
        org.mockito.ArgumentCaptor<Customer> captor = org.mockito.ArgumentCaptor.forClass(Customer.class);
        verify(repository).create(captor.capture());
        assertThat(captor.getValue().getCustomerType()).isEqualTo("B2B");
        assertThat(captor.getValue().isBillWiseEnabled()).isTrue();
        assertThat(captor.getValue().getRouteCode()).isEqualTo("RT-1");
        assertThat(captor.getValue().isEcommerceFlag()).isTrue();
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("CUSTOMER"), eq(10L),
                eq("CREATE"), isNull(), anyString());
    }

    @Test
    void createDefaultsCustomerTypeToB2C() {
        when(repository.codeExists(42L, "ACME", null)).thenReturn(false);
        when(repository.create(any(Customer.class))).thenAnswer(i -> i.getArgument(0));

        CustomerDto.CustomerResponse response = service.create(
                new CustomerDto.CreateCustomerRequest(" acme ", "Acme Legal", "Acme", null, "999", "a@b.com",
                        null, new BigDecimal("1000.00"), 30, null, null, null, null));

        assertThat(response.customerType()).isEqualTo("B2C");
        assertThat(response.billWiseEnabled()).isFalse();
        assertThat(response.ecommerceFlag()).isFalse();
    }

    @Test
    void rejectsUpdateWhenVersionWasChanged() {
        Customer existing = customer(10L, "ACME", 2L);
        when(repository.findById(42L, 10L)).thenReturn(Optional.of(existing));
        when(repository.update(any(Customer.class), eq(1L))).thenReturn(Optional.empty());

        var request = new CustomerDto.UpdateCustomerRequest("Acme Legal", "Acme", null, null, null, null,
                new BigDecimal("10.00"), 0, null, null, null, null, true, 1L);
        assertThatThrownBy(() -> service.update(10L, request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("changed");
    }

    @Test
    void getAndListRecordSensitiveReadAudits() {
        when(repository.findById(42L, 10L)).thenReturn(Optional.of(customer(10L, "ACME", 0L)));
        when(repository.findAll(42L, null, null, 20, 0)).thenReturn(List.of(customer(10L, "ACME", 0L)));
        when(repository.count(42L, null, null)).thenReturn(1L);

        service.get(10L);
        service.list(null, null, 0, 20);

        verify(sensitiveReadAuditor).recordRead("CUSTOMER", 10L);
        verify(sensitiveReadAuditor).recordListRead("CUSTOMER", 1);
    }

    private Customer customer(Long id, String code, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Customer(id, 42L, code, "Legal", "Display", null, null, null, null,
                new BigDecimal("100.00"), 0, "B2C", false, null, false, true, version, now, now, 1L, null, List.of());
    }
}
