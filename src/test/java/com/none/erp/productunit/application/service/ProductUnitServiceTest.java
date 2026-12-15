package com.none.erp.productunit.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.product.contract.ProductContract;
import com.none.erp.productunit.application.dto.ProductUnitDto;
import com.none.erp.productunit.domain.exception.ProductUnitExceptions;
import com.none.erp.productunit.domain.model.ProductUnit;
import com.none.erp.productunit.domain.repository.ProductUnitRepository;
import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.shared.infrastructure.constant.SecurityConstants;
import com.none.erp.unit.contract.UnitContract;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductUnitServiceTest {
    @Mock private ProductUnitRepository repository;
    @Mock private ProductContract productContract;
    @Mock private UnitContract unitContract;
    @Mock private AuditLogWriter auditLogWriter;
    @Mock private ObjectMapper objectMapper;
    @InjectMocks private ProductUnitService service;

    @AfterEach
    void clearContext() { CurrentUserContext.clear(); }

    @Test
    void createAssignsAuthenticatedOrganizationAndAuditUsers() {
        CurrentUserContext.set(7L, 42L);
        when(productContract.existsInOrganization(42L, 100L)).thenReturn(true);
        when(unitContract.existsInOrganization(42L, 3L)).thenReturn(true);
        when(repository.existsByProductAndUnit(100L, 3L, 42L)).thenReturn(false);
        when(repository.create(any(ProductUnit.class))).thenAnswer(invocation -> {
            ProductUnit value = invocation.getArgument(0);
            return new ProductUnit(55L, value.getOrganizationId(), value.getProductId(), value.getUnitId(),
                    value.getConversionFactor(), value.isBase(), value.isBarcodeRequired(), value.getVersion(),
                    value.getCreatedAt(), value.getUpdatedAt(), value.getCreatedBy(), value.getUpdatedBy());
        });

        ProductUnitDto.ProductUnitResponse response = service.create(
                new ProductUnitDto.CreateProductUnitRequest(100L, 3L, new BigDecimal("2.000000"), false, true));

        assertThat(response.organizationId()).isEqualTo(42L);
        ArgumentCaptor<ProductUnit> captor = ArgumentCaptor.forClass(ProductUnit.class);
        verify(repository).create(captor.capture());
        assertThat(captor.getValue().getOrganizationId()).isEqualTo(42L);
        assertThat(captor.getValue().getCreatedBy()).isEqualTo(7L);
        assertThat(captor.getValue().getUpdatedBy()).isEqualTo(7L);
        verify(auditLogWriter).write(eq(42L), eq(7L), eq("PRODUCT_UNIT"), eq(55L), eq("CREATE"), eq(null), any());
    }

    @Test
    void normalUserCannotReadAnotherOrganizationsProductUnit() {
        CurrentUserContext.set(7L, 42L);
        when(repository.findByIdRaw(55L, 42L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.get(55L)).isInstanceOf(ProductUnitExceptions.NotFound.class);
        verify(productContract, never()).existsInOrganization(any(), any());
    }

    @Test
    void superadminCanUpdateRecordFromAnotherOrganizationAndAuditOwnerTenant() {
        CurrentUserContext.set(1L, 42L, List.of(SecurityConstants.ROLE_SUPER_ADMIN), null);
        ProductUnit existing = unit(55L, 99L, 4L, 1L, 0L);
        ProductUnit saved = unit(55L, 99L, 4L, 1L, 1L);
        when(repository.findByIdRaw(55L, null)).thenReturn(Optional.of(existing));
        when(productContract.existsInOrganization(null, 4L)).thenReturn(true);
        when(repository.findBaseByProductId(4L, null)).thenReturn(Optional.of(existing));
        when(repository.update(any(ProductUnit.class), eq(null), eq(0L))).thenReturn(Optional.of(saved));

        ProductUnitDto.ProductUnitResponse response = service.update(55L,
                new ProductUnitDto.UpdateProductUnitRequest(new BigDecimal("1.000000"), true, false, 0L));

        assertThat(response.organizationId()).isEqualTo(99L);
        verify(repository).update(any(ProductUnit.class), eq(null), eq(0L));
        verify(auditLogWriter).write(eq(99L), eq(1L), eq("PRODUCT_UNIT"), eq(55L), eq("UPDATE"), any(), any());
    }

    @Test
    void staleUpdateReturnsVersionConflict() {
        CurrentUserContext.set(7L, 42L);
        ProductUnit existing = unit(55L, 42L, 4L, 1L, 2L);
        when(repository.findByIdRaw(55L, 42L)).thenReturn(Optional.of(existing));
        when(productContract.existsInOrganization(42L, 4L)).thenReturn(true);
        when(repository.update(any(ProductUnit.class), eq(42L), eq(1L))).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.update(55L,
                new ProductUnitDto.UpdateProductUnitRequest(new BigDecimal("2.000000"), false, false, 1L)))
                .isInstanceOf(ProductUnitExceptions.VersionConflict.class);
        verify(auditLogWriter, never()).write(any(), any(), any(), any(), any(), any(), any());
    }

    @Test
    void listScopesProductAndUsesPagedRepositoryCalls() {
        CurrentUserContext.set(7L, 42L);
        when(productContract.existsInOrganization(42L, 4L)).thenReturn(true);
        when(repository.countByProductId(4L, 42L)).thenReturn(1L);
        when(repository.findByProductId(4L, 42L, 10, 0)).thenReturn(List.of(unit(55L, 42L, 4L, 1L, 0L)));

        PageResponse<ProductUnitDto.ProductUnitResponse> page = service.list(4L, 0, 10);

        assertThat(page.totalElements()).isEqualTo(1L);
        verify(repository).findByProductId(4L, 42L, 10, 0);
    }

    private ProductUnit unit(Long id, Long organizationId, Long productId, Long unitId, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new ProductUnit(id, organizationId, productId, unitId, new BigDecimal("1.000000"),
                false, false, version, now, now, 7L, 7L);
    }
}
