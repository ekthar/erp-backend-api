package com.ruledbooks.erp.variant.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.ruledbooks.erp.shared.infrastructure.audit.AuditLogWriter;
import com.ruledbooks.erp.shared.infrastructure.security.CurrentUserContext;
import com.ruledbooks.erp.variant.application.dto.VariantDto;
import com.ruledbooks.erp.variant.domain.exception.VariantExceptions;
import com.ruledbooks.erp.variant.domain.model.Variant;
import com.ruledbooks.erp.variant.domain.repository.VariantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class VariantServiceTest {

    @Mock
    private VariantRepository variantRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @InjectMocks
    private VariantService variantService;

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void createVariantScopesProductToAuthenticatedOrganizationAndAudits() {
        CurrentUserContext.set(7L, 42L);
        Map<String, Object> attributes = Map.of("size", "Large", "color", "Blue");

        when(variantRepository.productExists(100L, 42L)).thenReturn(true);
        when(variantRepository.create(any(Variant.class), any(String.class)))
                .thenAnswer(invocation -> {
                    Variant variant = invocation.getArgument(0);
                    return variant(200L, variant.getProductId(), variant.getVersion());
                });

        VariantDto.VariantResponse response = variantService.create(
                new VariantDto.CreateVariantRequest(
                        100L,
                        " BLUE-L ",
                        "Blue Large",
                        attributes
                )
        );

        assertThat(response.id()).isEqualTo(200L);
        assertThat(response.productId()).isEqualTo(100L);
        assertThat(response.variantCode()).isEqualTo("BLUE-L");
        verify(variantRepository).productExists(100L, 42L);
        verify(variantRepository).existsByCodeAndProductId("BLUE-L", 100L);
        verify(auditLogWriter).write(
                eq(42L),
                eq(7L),
                eq("PRODUCT_VARIANT"),
                eq(200L),
                eq("CREATE"),
                eq(null),
                any(String.class)
        );
    }

    @Test
    void createVariantRejectsProductOutsideOrganization() {
        CurrentUserContext.set(7L, 42L);
        when(variantRepository.productExists(100L, 42L)).thenReturn(false);

        assertThatThrownBy(() -> variantService.create(
                new VariantDto.CreateVariantRequest(100L, "BLUE-L", "Blue Large", null)
        )).isInstanceOf(VariantExceptions.ProductNotFound.class);

        verify(variantRepository, never()).create(any(Variant.class), any(String.class));
    }

    @Test
    void updateVariantPassesExpectedVersionAndReturnsConflictWhenStale() {
        CurrentUserContext.set(7L, 42L);
        when(variantRepository.findById(200L, 42L))
                .thenReturn(Optional.of(variant(200L, 100L, 3L)));
        when(variantRepository.update(any(Variant.class), eq(42L), eq(2L), any(String.class)))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> variantService.update(
                200L,
                new VariantDto.UpdateVariantRequest(
                        "Updated variant",
                        Map.of("size", "XL"),
                        true,
                        2L
                )
        )).isInstanceOf(VariantExceptions.VersionConflict.class);

        verify(auditLogWriter, never()).write(
                any(), any(), any(), any(), any(), any(), any()
        );
    }

    @Test
    void updateVariantPreservesAttributesWhenOmitted() {
        CurrentUserContext.set(7L, 42L);
        when(variantRepository.findById(200L, 42L))
                .thenReturn(Optional.of(variant(200L, 100L, 3L)));
        when(variantRepository.update(any(Variant.class), eq(42L), eq(3L), any(String.class)))
                .thenAnswer(invocation -> {
                    Variant changed = invocation.getArgument(0);
                    return Optional.of(changed);
                });

        VariantDto.VariantResponse response = variantService.update(
                200L,
                new VariantDto.UpdateVariantRequest("New name", null, true, 3L)
        );

        assertThat(response.attributes()).containsEntry("size", "Large");
        verify(variantRepository).update(any(Variant.class), eq(42L), eq(3L), any(String.class));
    }

    private Variant variant(Long id, Long productId, Long version) {
        OffsetDateTime now = OffsetDateTime.now();
        return new Variant(
                id,
                productId,
                "BLUE-L",
                "Blue Large",
                Map.of("size", "Large"),
                true,
                version,
                now,
                now
        );
    }
}
