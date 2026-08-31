package com.none.erp.barcode.application.service;

import com.none.erp.barcode.application.dto.BarcodeDto;
import com.none.erp.barcode.domain.exception.BarcodeExceptions;
import com.none.erp.barcode.domain.model.Barcode;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.barcode.infrastructure.barcode.Code128Encoder;
import com.none.erp.barcode.infrastructure.barcode.PngBarcodeRenderer;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

@Service
public class BarcodeLabelService {

    private static final int MAX_LABEL_ITEMS = 50;
    private static final int MAX_COPIES_PER_ITEM = 100;

    private final BarcodeRepository barcodeRepository;
    private final PngBarcodeRenderer labelRenderer;

    public BarcodeLabelService(BarcodeRepository barcodeRepository, PngBarcodeRenderer labelRenderer) {
        this.barcodeRepository = barcodeRepository;
        this.labelRenderer = labelRenderer;
    }

    @Transactional(readOnly = true)
    public byte[] printLabels(BarcodeDto.LabelPrintRequest request) {
        Long organizationId = requiredOrganizationId();
        List<BarcodeDto.LabelItem> items = request.items();

        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("At least one label item is required");
        }
        if (items.size() > MAX_LABEL_ITEMS) {
            throw new IllegalArgumentException(
                    "A label sheet is limited to " + MAX_LABEL_ITEMS + " items");
        }

        List<PngBarcodeRenderer.Label> labels = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            labels.addAll(renderItemLabels(organizationId, items.get(index), index + 1));
        }
        return labelRenderer.renderPng(labels);
    }

    @Transactional(readOnly = true)
    public byte[] previewLabel(String barcode) {
        Long organizationId = requiredOrganizationId();
        String normalizedBarcode = normalizeRequired(barcode);
        PngBarcodeRenderer.Label label = labelFor(organizationId, normalizedBarcode);
        return labelRenderer.renderPng(List.of(label));
    }

    private List<PngBarcodeRenderer.Label> renderItemLabels(
            Long organizationId,
            BarcodeDto.LabelItem item,
            int itemNumber
    ) {
        String normalizedBarcode = item.barcode() == null || item.barcode().isBlank()
                ? null
                : item.barcode().trim();
        if (normalizedBarcode == null) {
            throw new IllegalArgumentException("Label item " + itemNumber + " is missing a barcode");
        }

        int copies = item.copies() == null ? 1 : item.copies();
        if (copies < 1 || copies > MAX_COPIES_PER_ITEM) {
            throw new IllegalArgumentException("Label item " + itemNumber
                    + " copies must be between 1 and " + MAX_COPIES_PER_ITEM);
        }

        PngBarcodeRenderer.Label label = labelFor(organizationId, normalizedBarcode);
        List<PngBarcodeRenderer.Label> labels = new ArrayList<>(copies);
        for (int copy = 0; copy < copies; copy++) {
            labels.add(label);
        }
        return labels;
    }

    private PngBarcodeRenderer.Label labelFor(Long organizationId, String barcode) {
        Barcode barcodeRow = barcodeRepository
                .findByValueAndOrganizationId(barcode, organizationId)
                .orElseThrow(() -> new BarcodeExceptions.LookupNotFound(barcode));
        BarcodeRepository.ProductSummary product = barcodeRepository
                .findProductSummary(barcodeRow.getProductId(), organizationId)
                .orElseThrow(() -> new BarcodeExceptions.ProductNotFound(barcodeRow.getProductId()));

        return new PngBarcodeRenderer.Label(
                Code128Encoder.encode(barcodeRow.getBarcode()),
                product.name(),
                barcodeRow.getBarcode()
        );
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
    }

    private String normalizeRequired(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Barcode must not be blank");
        }
        return value.trim();
    }
}
