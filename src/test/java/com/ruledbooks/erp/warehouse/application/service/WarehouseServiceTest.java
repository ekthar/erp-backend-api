package com.ruledbooks.erp.warehouse.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import com.ruledbooks.erp.warehouse.application.dto.WarehouseDto;
import com.ruledbooks.erp.warehouse.domain.exception.WarehouseExceptions;
import com.ruledbooks.erp.warehouse.domain.model.Warehouse;
import com.ruledbooks.erp.warehouse.domain.repository.WarehouseRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WarehouseServiceTest {

    @Mock
    private WarehouseRepository warehouseRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private WarehouseService warehouseService;

    @BeforeEach
    void setUp() {
        warehouseService = new WarehouseService(
                warehouseRepository,
                auditLogWriter,
                new ObjectMapper()
        );
        CurrentUserContext.set(7L, 42L);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void createsWarehouseWithSafeDefaultsAndWritesAudit() {
        Warehouse saved = warehouse(
                10L,
                5L,
                "MAIN",
                "Main warehouse",
                "STANDARD",
                true,
                false,
                true,
                0L
        );

        when(warehouseRepository.storeExists(5L, 42L)).thenReturn(true);
        when(warehouseRepository.existsByCodeAndStoreId("MAIN", 5L)).thenReturn(false);
        when(warehouseRepository.create(any(Warehouse.class))).thenReturn(saved);

        WarehouseDto.WarehouseResponse response = warehouseService.create(
                new WarehouseDto.CreateWarehouseRequest(
                        5L,
                        "MAIN",
                        "Main warehouse",
                        null,
                        null,
                        null
                )
        );

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.warehouseType()).isEqualTo("STANDARD");
        assertThat(response.stockWarehouse()).isTrue();
        assertThat(response.allowNegativeStock()).isFalse();

        ArgumentCaptor<Warehouse> captor = ArgumentCaptor.forClass(Warehouse.class);
        verify(warehouseRepository).create(captor.capture());
        assertThat(captor.getValue().getCode()).isEqualTo("MAIN");
        verify(auditLogWriter).write(42L, 7L, "WAREHOUSE", 10L, "CREATE", null,
                "{\"id\":10,\"storeId\":5,\"code\":\"MAIN\",\"name\":\"Main warehouse\",\"warehouseType\":\"STANDARD\",\"stockWarehouse\":true,\"allowNegativeStock\":false,\"active\":true,\"version\":0}");
    }

    @Test
    void rejectsStoreOutsideCurrentOrganization() {
        when(warehouseRepository.storeExists(5L, 42L)).thenReturn(false);

        assertThatThrownBy(() -> warehouseService.create(
                new WarehouseDto.CreateWarehouseRequest(
                        5L,
                        "MAIN",
                        "Main warehouse",
                        null,
                        null,
                        null
                )
        )).isInstanceOf(WarehouseExceptions.StoreNotFound.class);

        verify(warehouseRepository, never()).create(any(Warehouse.class));
    }

    @Test
    void rejectsUpdateWhenVersionIsStale() {
        Warehouse existing = warehouse(
                10L,
                5L,
                "MAIN",
                "Main warehouse",
                "STANDARD",
                true,
                false,
                true,
                4L
        );

        when(warehouseRepository.findById(10L, 42L)).thenReturn(Optional.of(existing));
        when(warehouseRepository.update(any(Warehouse.class), eq(42L), eq(3L)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> warehouseService.update(
                10L,
                new WarehouseDto.UpdateWarehouseRequest(
                        "Updated warehouse",
                        null,
                        true,
                        false,
                        true,
                        3L
                )
        )).isInstanceOf(WarehouseExceptions.VersionConflict.class);

        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    private Warehouse warehouse(
            Long id,
            Long storeId,
            String code,
            String name,
            String warehouseType,
            Boolean stockWarehouse,
            Boolean allowNegativeStock,
            Boolean active,
            Long version
    ) {
        OffsetDateTime now = OffsetDateTime.parse("2026-08-20T10:00:00Z");
        return new Warehouse(
                id,
                storeId,
                code,
                name,
                warehouseType,
                stockWarehouse,
                allowNegativeStock,
                active,
                version,
                now,
                now
        );
    }
}
