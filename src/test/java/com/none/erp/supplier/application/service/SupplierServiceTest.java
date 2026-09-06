package com.none.erp.supplier.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.supplier.application.dto.SupplierDto;
import com.none.erp.supplier.domain.exception.SupplierExceptions;
import com.none.erp.supplier.domain.model.Supplier;
import com.none.erp.supplier.domain.repository.SupplierRepository;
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
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SupplierServiceTest {

    @Mock
    private SupplierRepository repository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private SupplierService service;

    @BeforeEach
    void setUp() {
        CurrentUserContext.set(7L, 42L);
        service = new SupplierService(repository, auditLogWriter,
                new ObjectMapper().registerModule(new JavaTimeModule()));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void createsNormalizedSupplier() {
        when(repository.codeExists(42L, "SUP1", null)).thenReturn(false);
        when(repository.create(any(Supplier.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SupplierDto.SupplierResponse response = service.create(
                new SupplierDto.CreateSupplierRequest(
                        " sup1 ",
                        "Supplier One",
                        "Supplier 1",
                        null,
                        null,
                        null,
                        "S-001",
                        30,
                        new BigDecimal("100.00"),
                        "b2b",
                        true,
                        "RT-9"));

        assertThat(response.code()).isEqualTo("SUP1");
        assertThat(response.supplierCode()).isEqualTo("S-001");
        assertThat(response.supplierType()).isEqualTo("B2B");
        assertThat(response.billWiseEnabled()).isTrue();
        assertThat(response.routeCode()).isEqualTo("RT-9");
    }

    @Test
    void createDefaultsSupplierTypeToB2B() {
        when(repository.codeExists(42L, "SUP2", null)).thenReturn(false);
        when(repository.create(any(Supplier.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        SupplierDto.SupplierResponse response = service.create(
                new SupplierDto.CreateSupplierRequest(
                        "SUP2", "Legal", "Display", null, null, null, null, null,
                        new BigDecimal("10.00"), null, null, null));

        assertThat(response.supplierType()).isEqualTo("B2B");
        assertThat(response.billWiseEnabled()).isFalse();
    }

    @Test
    void rejectsDuplicateCode() {
        when(repository.codeExists(42L, "SUP1", null)).thenReturn(true);

        assertThatThrownBy(() -> service.create(
                new SupplierDto.CreateSupplierRequest(
                        "SUP1", "Legal", "Display", null, null, null, null, null,
                        new BigDecimal("10.00"), null, null, null)))
                .isInstanceOf(SupplierExceptions.AlreadyExists.class);
        verifyNoInteractions(auditLogWriter);
    }

    @Test
    void returnsNotFoundForMissingSupplier() {
        when(repository.findById(eq(42L), eq(9L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(9L))
                .isInstanceOf(SupplierExceptions.NotFound.class);
    }

    @Test
    void returnsVersionConflictOnStaleUpdate() {
        Supplier existing = supplier(9L, 0L);
        when(repository.findById(eq(42L), eq(9L))).thenReturn(Optional.of(existing));
        when(repository.update(any(Supplier.class), eq(7L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(9L,
                new SupplierDto.UpdateSupplierRequest(
                        "Legal", "Display", null, null, null, null, null,
                        new BigDecimal("50.00"), null, null, null, true, 7L)))
                .isInstanceOf(SupplierExceptions.VersionConflict.class);
    }

    private Supplier supplier(Long id, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Supplier(
                id, 42L, "SUP1", "Legal", "Display", null, null, null, "S-001", 30,
                new BigDecimal("100.00"), "B2B", false, null, true, version, now, now, 7L, 7L);
    }

    @Test
    void listsSuppliers() {
        when(repository.findAll(eq(42L), any(), any(), eq(10), eq(0)))
                .thenReturn(List.of(supplier(1L, 0L)));
        when(repository.count(eq(42L), any(), any())).thenReturn(1L);

        var page = service.list(null, null, 0, 10);

        assertThat(page.content()).hasSize(1);
        assertThat(page.totalElements()).isEqualTo(1L);
    }
}
