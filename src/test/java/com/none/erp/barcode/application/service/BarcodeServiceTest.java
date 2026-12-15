package com.none.erp.barcode.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.barcode.application.dto.BarcodeDto;
import com.none.erp.barcode.domain.model.Barcode;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BarcodeServiceTest {

    @Mock
    private BarcodeRepository barcodeRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    @Spy
    private ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private com.none.erp.shared.infrastructure.cache.ProductLookupCache productLookupCache;

    @InjectMocks
    private BarcodeService barcodeService;

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void ensureAutoBarcodeCreatesUniqueNumericBarcodeWhenMissing() {
        CurrentUserContext.set(7L, 42L);
        when(barcodeRepository.productExists(100L, 42L)).thenReturn(true);
        when(barcodeRepository.findByProductIdAndKind(100L, 42L, "AUTO"))
                .thenReturn(Optional.empty());
        when(barcodeRepository.nextAutoBarcode()).thenReturn("100000000000");
        when(barcodeRepository.create(
                eq(100L),
                eq("100000000000"),
                eq("AUTO"),
                eq("AUTO"),
                eq(true),
                any(OffsetDateTime.class)
        )).thenReturn(barcode(10L, 100L, "100000000000", "AUTO", true, 0L));

        BarcodeDto.BarcodeResponse response = barcodeService.ensureAutoBarcode(100L);

        assertThat(response.barcode()).isEqualTo("100000000000");
        assertThat(response.kind()).isEqualTo("AUTO");
        assertThat(response.primary()).isTrue();
    }

    @Test
    void replaceManualBarcodeCanAddManualValueWithoutRemovingAutoValue() {
        CurrentUserContext.set(7L, 42L);
        when(barcodeRepository.productExists(100L, 42L)).thenReturn(true);
        when(barcodeRepository.findByProductIdAndKind(100L, 42L, "MANUAL"))
                .thenReturn(Optional.empty());
        when(barcodeRepository.create(
                eq(100L),
                eq("8901234567890"),
                eq("MANUAL"),
                eq("MANUAL"),
                eq(false),
                any(OffsetDateTime.class)
        )).thenReturn(barcode(11L, 100L, "8901234567890", "MANUAL", false, 0L));
        when(barcodeRepository.findByProductId(100L, 42L))
                .thenReturn(List.of(
                        barcode(10L, 100L, "100000000000", "AUTO", true, 0L),
                        barcode(11L, 100L, "8901234567890", "MANUAL", false, 0L)
                ));

        List<BarcodeDto.BarcodeResponse> response = barcodeService.replaceManualBarcode(
                100L,
                new BarcodeDto.ManualBarcodeRequest("8901234567890", null)
        );

        assertThat(response).hasSize(2);
        assertThat(response).extracting(BarcodeDto.BarcodeResponse::kind)
                .containsExactly("AUTO", "MANUAL");
    }

    @Test
    void lookupScopesBarcodeResolutionToAuthenticatedOrganization() {
        CurrentUserContext.set(7L, 42L);
        when(barcodeRepository.findByValueAndOrganizationId("100000000000", 42L))
                .thenReturn(Optional.of(barcode(10L, 100L, "100000000000", "AUTO", true, 0L)));

        BarcodeDto.BarcodeLookupResponse response = barcodeService.lookup(" 100000000000 ");

        assertThat(response.productId()).isEqualTo(100L);
        verify(barcodeRepository).findByValueAndOrganizationId("100000000000", 42L);
    }

    private Barcode barcode(
            Long id,
            Long productId,
            String value,
            String kind,
            boolean primary,
            Long version
    ) {
        return new Barcode(
                id,
                productId,
                null,
                null,
                value,
                kind,
                kind,
                primary,
                version,
                OffsetDateTime.now()
        );
    }
}
