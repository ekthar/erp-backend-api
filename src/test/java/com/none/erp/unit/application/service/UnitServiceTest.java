package com.none.erp.unit.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.unit.application.dto.UnitDto.CreateUnitRequest;
import com.none.erp.unit.application.dto.UnitDto.UnitResponse;
import com.none.erp.unit.application.dto.UnitDto.UpdateUnitRequest;
import com.none.erp.unit.domain.exception.UnitAlreadyExistsException;
import com.none.erp.unit.domain.exception.UnitVersionConflictException;
import com.none.erp.unit.domain.model.Unit;
import com.none.erp.unit.domain.repository.UnitRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UnitServiceTest {

    @Mock
    private UnitRepository unitRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private UnitService unitService;

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void createUnitUsesAuthenticatedOrganizationAndNormalizesCode() {
        CurrentUserContext.set(7L, 42L);
        when(unitRepository.existsByCodeAndOrganizationId("kg", 42L)).thenReturn(false);
        when(unitRepository.create(any(Unit.class))).thenAnswer(invocation -> withId(invocation.getArgument(0), 100L));

        UnitResponse response = unitService.createUnit(
                new CreateUnitRequest(" KG ", " Kilogram ", 3)
        );

        assertThat(response.id()).isEqualTo(100L);
        assertThat(response.organizationId()).isEqualTo(42L);
        assertThat(response.code()).isEqualTo("kg");
        assertThat(response.name()).isEqualTo("Kilogram");
        assertThat(response.decimalScale()).isEqualTo(3);

        ArgumentCaptor<Unit> unitCaptor = ArgumentCaptor.forClass(Unit.class);
        verify(unitRepository).create(unitCaptor.capture());
        assertThat(unitCaptor.getValue().getOrganizationId()).isEqualTo(42L);
        assertThat(unitCaptor.getValue().getCode()).isEqualTo("kg");
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("UNIT"), eq(100L), eq("CREATE"), eq(null), any(String.class));
    }

    @Test
    void createUnitRejectsDuplicateCodeWithinOrganization() {
        CurrentUserContext.set(7L, 42L);
        when(unitRepository.existsByCodeAndOrganizationId("kg", 42L)).thenReturn(true);

        assertThatThrownBy(() -> unitService.createUnit(
                new CreateUnitRequest("KG", "Kilogram", 3)
        )).isInstanceOf(UnitAlreadyExistsException.class);

        verify(unitRepository, never()).create(any(Unit.class));
    }

    @Test
    void listUnitsScopesSearchAndPaginationToOrganization() {
        CurrentUserContext.set(7L, 42L);
        when(unitRepository.countByOrganizationId(42L, "kg")).thenReturn(1L);
        when(unitRepository.findAllByOrganizationId(42L, 10, 0, "kg"))
                .thenReturn(List.of(unit(100L, 42L, 0L)));

        PageResponse<UnitResponse> page = unitService.getUnits(0, 10, "kg");

        assertThat(page.content()).hasSize(1);
        assertThat(page.totalElements()).isEqualTo(1L);
        verify(unitRepository).countByOrganizationId(42L, "kg");
        verify(unitRepository).findAllByOrganizationId(42L, 10, 0, "kg");
    }

    @Test
    void updateUnitPassesExpectedVersionAndAuditsChange() {
        CurrentUserContext.set(7L, 42L);
        Unit existing = unit(100L, 42L, 2L);
        when(unitRepository.findByIdAndOrganizationId(100L, 42L)).thenReturn(Optional.of(existing));
        when(unitRepository.update(any(Unit.class), eq(2L)))
                .thenAnswer(invocation -> Optional.of(unit(100L, 42L, 3L, "kg", "Kilogram", 4)));

        UnitResponse response = unitService.updateUnit(
                100L,
                new UpdateUnitRequest("Kilogram", 4, 2L)
        );

        assertThat(response.version()).isEqualTo(3L);
        assertThat(response.decimalScale()).isEqualTo(4);
        verify(unitRepository).update(any(Unit.class), eq(2L));
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("UNIT"), eq(100L), eq("UPDATE"), any(String.class), any(String.class));
    }

    @Test
    void updateUnitReturnsConflictWhenExpectedVersionIsStale() {
        CurrentUserContext.set(7L, 42L);
        when(unitRepository.findByIdAndOrganizationId(100L, 42L)).thenReturn(Optional.of(unit(100L, 42L, 3L)));
        when(unitRepository.update(any(Unit.class), eq(2L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> unitService.updateUnit(
                100L,
                new UpdateUnitRequest("Kilogram", 4, 2L)
        )).isInstanceOf(UnitVersionConflictException.class);

        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void mutationsRequireOrganizationContext() {
        assertThatThrownBy(() -> unitService.createUnit(
                new CreateUnitRequest("kg", "Kilogram", 3)
        )).isInstanceOf(MissingOrganizationContextException.class);

        verify(unitRepository, never()).create(any(Unit.class));
    }

    private Unit unit(Long id, Long organizationId, Long version) {
        return unit(id, organizationId, version, "kg", "Kilogram", 3);
    }

    private Unit unit(Long id, Long organizationId, Long version, String code, String name, Integer decimalScale) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Unit(id, organizationId, code, name, decimalScale, version, now, now, 1L, null);
    }

    private Unit withId(Unit unit, Long id) {
        return new Unit(
                id,
                unit.getOrganizationId(),
                unit.getCode(),
                unit.getName(),
                unit.getDecimalScale(),
                unit.getVersion(),
                unit.getCreatedAt(),
                unit.getUpdatedAt(),
                unit.getCreatedBy(),
                unit.getUpdatedBy()
        );
    }
}
