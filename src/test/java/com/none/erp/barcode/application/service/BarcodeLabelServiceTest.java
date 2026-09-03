package com.none.erp.barcode.application.service;

import com.none.erp.barcode.application.dto.BarcodeDto;
import com.none.erp.barcode.domain.exception.BarcodeExceptions;
import com.none.erp.barcode.domain.model.Barcode;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.barcode.infrastructure.barcode.PngBarcodeRenderer;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class BarcodeLabelServiceTest {

    @Mock
    private BarcodeRepository barcodeRepository;

    @Mock
    private PngBarcodeRenderer labelRenderer;

    @InjectMocks
    private BarcodeLabelService labelService;

    @Captor
    private ArgumentCaptor<List<PngBarcodeRenderer.Label>> labelCaptor;

    @AfterEach
    void clearContext() {
        CurrentUserContext.clear();
    }

    @Test
    void printLabelsRendersOneLabelPerCopyFromStoredBarcode() {
        CurrentUserContext.set(7L, 42L);
        when(barcodeRepository.findByValueAndOrganizationId("4006381333931", 42L))
                .thenReturn(Optional.of(barcode(10L, 100L, "4006381333931", "MANUAL", false, 0L)));
        when(barcodeRepository.findProductSummary(100L, 42L))
                .thenReturn(Optional.of(new BarcodeRepository.ProductSummary("SKU-1", "Widget")));
        when(labelRenderer.renderPng(anyList(), any())).thenReturn(new byte[] {1, 2});

        byte[] png = labelService.printLabels(new BarcodeDto.LabelPrintRequest(
                List.of(new BarcodeDto.LabelItem(" 4006381333931 ", 3))));

        assertThat(png).containsExactly(1, 2);
        verify(labelRenderer).renderPng(labelCaptor.capture(), any());
        assertThat(labelCaptor.getValue()).hasSize(3);
        PngBarcodeRenderer.Label label = labelCaptor.getValue().get(0);
        assertThat(label.title()).isEqualTo("Widget");
        assertThat(label.subtitle()).isEqualTo("4006381333931");
        // Code128-B: START_B + digit values + checksum + STOP.
        assertThat(label.bits()).startsWith("11010010000").endsWith("1100011101011");
    }

    @Test
    void previewLabelRendersSingleLabelForTrimmedBarcode() {
        CurrentUserContext.set(7L, 42L);
        when(barcodeRepository.findByValueAndOrganizationId("100000000000", 42L))
                .thenReturn(Optional.of(barcode(10L, 100L, "100000000000", "AUTO", true, 0L)));
        when(barcodeRepository.findProductSummary(100L, 42L))
                .thenReturn(Optional.of(new BarcodeRepository.ProductSummary("SKU-1", "Widget")));
        when(labelRenderer.renderPng(anyList(), any())).thenReturn(new byte[] {9});

        byte[] png = labelService.previewLabel(" 100000000000 ");

        assertThat(png).containsExactly(9);
        verify(labelRenderer).renderPng(labelCaptor.capture(), any());
        assertThat(labelCaptor.getValue()).hasSize(1);
    }

    @Test
    void printLabelsRejectsUnknownBarcode() {
        CurrentUserContext.set(7L, 42L);
        when(barcodeRepository.findByValueAndOrganizationId("999", 42L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> labelService.printLabels(
                new BarcodeDto.LabelPrintRequest(List.of(new BarcodeDto.LabelItem("999", 1)))))
                .isInstanceOf(BarcodeExceptions.LookupNotFound.class);
    }

    @Test
    void printLabelsRejectsItemsWithoutBarcode() {
        CurrentUserContext.set(7L, 42L);

        assertThatThrownBy(() -> labelService.printLabels(
                new BarcodeDto.LabelPrintRequest(List.of(new BarcodeDto.LabelItem("  ", 1)))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("is missing a barcode");
    }

    @Test
    void printLabelsRejectsCopiesOutsideBounds() {
        CurrentUserContext.set(7L, 42L);

        assertThatThrownBy(() -> labelService.printLabels(
                new BarcodeDto.LabelPrintRequest(List.of(new BarcodeDto.LabelItem("4006381333931", 0)))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("copies must be between 1 and 100");
    }

    @Test
    void printLabelsRejectsOversizedSheets() {
        CurrentUserContext.set(7L, 42L);
        List<BarcodeDto.LabelItem> items = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            items.add(new BarcodeDto.LabelItem("B" + i, 1));
        }

        assertThatThrownBy(() -> labelService.printLabels(new BarcodeDto.LabelPrintRequest(items)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("limited to 50");
    }

    @Test
    void printLabelsRequiresOrganizationContext() {
        CurrentUserContext.set(7L, null, List.of(), null);

        assertThatThrownBy(() -> labelService.printLabels(
                new BarcodeDto.LabelPrintRequest(List.of(new BarcodeDto.LabelItem("4006381333931", 1)))))
                .isInstanceOf(MissingOrganizationContextException.class);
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
