package com.none.erp.location.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.location.application.dto.WarehouseLocationDto;
import com.none.erp.location.domain.exception.WarehouseLocationExceptions;
import com.none.erp.location.domain.model.WarehouseLocation;
import com.none.erp.location.domain.repository.WarehouseLocationRepository;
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

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.none.erp.location.domain.validation.WarehouseLocationParentValidator;

@ExtendWith(MockitoExtension.class)
class WarehouseLocationServiceTest {

    @Mock
    private WarehouseLocationRepository locationRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private WarehouseLocationService locationService;

    @BeforeEach
    void setUp() {
        locationService = new WarehouseLocationService(
                locationRepository,
                auditLogWriter,
                new ObjectMapper(),
                new WarehouseLocationParentValidator(locationRepository)
        );
        CurrentUserContext.set(7L, 42L);
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void rejectsParentFromAnotherWarehouse() {
        when(locationRepository.warehouseExists(5L, 42L)).thenReturn(true);
        when(locationRepository.parentExistsInWarehouse(99L, 5L, 42L)).thenReturn(false);

        assertThatThrownBy(() -> locationService.create(
                new WarehouseLocationDto.CreateLocationRequest(
                        5L,
                        "BIN-A",
                        "Bin A",
                        99L
                )
        )).isInstanceOf(WarehouseLocationExceptions.ParentNotFound.class);

        verify(locationRepository, never()).create(any(WarehouseLocation.class));
    }

    @Test
    void rejectsHierarchyCycleDuringUpdate() {
        WarehouseLocation existing = location(
                10L,
                5L,
                "ROOT",
                "Root",
                null,
                true,
                2L
        );
        WarehouseLocation proposedParent = location(
                11L,
                5L,
                "CHILD",
                "Child",
                10L,
                true,
                1L
        );

        when(locationRepository.findById(10L, 42L)).thenReturn(Optional.of(existing));
        when(locationRepository.parentExistsInWarehouse(11L, 5L, 42L)).thenReturn(true);
        when(locationRepository.findById(11L, 42L)).thenReturn(Optional.of(proposedParent));

        assertThatThrownBy(() -> locationService.update(
                10L,
                new WarehouseLocationDto.UpdateLocationRequest(
                        "Root",
                        11L,
                        true,
                        2L
                )
        )).isInstanceOf(WarehouseLocationExceptions.Cycle.class);

        verify(locationRepository, never()).update(any(WarehouseLocation.class), any(), any());
    }

    @Test
    void rejectsUpdateWhenVersionIsStale() {
        WarehouseLocation existing = location(
                10L,
                5L,
                "BIN-A",
                "Bin A",
                null,
                true,
                4L
        );

        when(locationRepository.findById(10L, 42L)).thenReturn(Optional.of(existing));
        when(locationRepository.update(any(WarehouseLocation.class), eq(42L), eq(3L)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> locationService.update(
                10L,
                new WarehouseLocationDto.UpdateLocationRequest(
                        "Updated bin",
                        null,
                        true,
                        3L
                )
        )).isInstanceOf(WarehouseLocationExceptions.VersionConflict.class);

        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    private WarehouseLocation location(
            Long id,
            Long warehouseId,
            String code,
            String name,
            Long parentId,
            Boolean active,
            Long version
    ) {
        OffsetDateTime now = OffsetDateTime.parse("2026-08-20T10:00:00Z");
        return new WarehouseLocation(
                id,
                warehouseId,
                code,
                name,
                parentId,
                active,
                version,
                now,
                now
        );
    }
}
