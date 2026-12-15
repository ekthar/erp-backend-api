package com.none.erp.barcode.application.service;

import com.none.erp.barcode.application.dto.BarcodeDto;
import com.none.erp.barcode.domain.exception.BarcodeExceptions;
import com.none.erp.barcode.domain.model.Barcode;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.barcode.infrastructure.barcode.Code128Encoder;
import com.none.erp.barcode.infrastructure.barcode.PngBarcodeRenderer;
import com.none.erp.shared.application.service.SystemConfigService;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Service
public class BarcodeLabelService {

    private final BarcodeRepository barcodeRepository;
    private final PngBarcodeRenderer labelRenderer;
    private SystemConfigService systemConfigService;

    public BarcodeLabelService(BarcodeRepository barcodeRepository, PngBarcodeRenderer labelRenderer) {
        this.barcodeRepository = barcodeRepository;
        this.labelRenderer = labelRenderer;
    }

    /**
     * Database override for the label limits (items 54 & 55). Optional so direct constructions
     * in tests keep working with the built-in defaults.
     */
    @Autowired(required = false)
    public void setSystemConfigService(SystemConfigService systemConfigService) {
        this.systemConfigService = systemConfigService;
    }

    @Transactional(readOnly = true)
    public byte[] printLabels(BarcodeDto.LabelPrintRequest request) {
        Long organizationId = requiredOrganizationId();
        List<BarcodeDto.LabelItem> items = request.items();

        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("At least one label item is required");
        }
        int maxItems = maxItems();
        if (items.size() > maxItems) {
            throw new IllegalArgumentException(
                    "A label sheet is limited to " + maxItems + " items");
        }

        PngBarcodeRenderer.LabelSize size = resolveSize(organizationId, request.labelSize());
        List<PngBarcodeRenderer.Label> labels = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            labels.addAll(renderItemLabels(organizationId, items.get(index), index + 1));
        }
        return labelRenderer.renderPng(labels, size);
    }

    @Transactional(readOnly = true)
    public byte[] previewLabel(String barcode) {
        Long organizationId = requiredOrganizationId();
        String normalizedBarcode = normalizeRequired(barcode);
        PngBarcodeRenderer.LabelSize size = resolveSize(organizationId, null);
        PngBarcodeRenderer.Label label = labelFor(organizationId, normalizedBarcode);
        return labelRenderer.renderPng(List.of(label), size);
    }

    @Transactional(readOnly = true)
    public BarcodeDto.LabelConfigResponse getLabelConfig() {
        Long organizationId = requiredOrganizationId();
        return response(organizationId, effectiveConfig(organizationId));
    }

    @Transactional
    public BarcodeDto.LabelConfigResponse updateLabelConfig(BarcodeDto.LabelConfigRequest request) {
        Long organizationId = requiredOrganizationId();
        String labelSize = request.labelSize().trim().toUpperCase(Locale.ROOT);
        barcodeRepository.saveLabelConfig(
                organizationId,
                labelSize,
                request.showOrganizationName() == null || request.showOrganizationName(),
                request.showMrp() == null || request.showMrp(),
                request.showPrice() == null || request.showPrice());
        return response(organizationId, effectiveConfig(organizationId));
    }

    private BarcodeRepository.BarcodeLabelConfig effectiveConfig(Long organizationId) {
        return barcodeRepository.findLabelConfig(organizationId)
                .orElseGet(() -> new BarcodeRepository.BarcodeLabelConfig(
                        defaultLabelSize(), true, true, true));
    }

    private PngBarcodeRenderer.LabelSize resolveSize(Long organizationId, String requestedSize) {
        String size = requestedSize != null && !requestedSize.isBlank()
                ? requestedSize.trim().toUpperCase(Locale.ROOT)
                : effectiveConfig(organizationId).labelSize();
        try {
            return PngBarcodeRenderer.LabelSize.valueOf(size);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Label size must be SMALL, MEDIUM, or LARGE");
        }
    }

    private String defaultLabelSize() {
        String size = systemConfigService == null
                ? "MEDIUM"
                : systemConfigService.getString("barcode.label.default-size", "MEDIUM");
        try {
            return PngBarcodeRenderer.LabelSize.valueOf(size.trim().toUpperCase(Locale.ROOT)).name();
        } catch (IllegalArgumentException e) {
            return PngBarcodeRenderer.LabelSize.MEDIUM.name();
        }
    }

    private int maxItems() {
        return systemConfigService == null
                ? 50
                : systemConfigService.getInt("barcode.label.max-items", 50);
    }

    private int maxCopies() {
        return systemConfigService == null
                ? 100
                : systemConfigService.getInt("barcode.label.max-copies", 100);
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
        int maxCopies = maxCopies();
        if (copies < 1 || copies > maxCopies) {
            throw new IllegalArgumentException("Label item " + itemNumber
                    + " copies must be between 1 and " + maxCopies);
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
        BarcodeRepository.BarcodeLabelConfig config = effectiveConfig(organizationId);

        String organizationName = config.showOrganizationName()
                ? barcodeRepository.findOrganizationName(organizationId).orElse(null)
                : null;
        String mrpLine = null;
        String priceLine = null;
        if (config.showMrp() || config.showPrice()) {
            BarcodeRepository.PricingSummary pricing = barcodeRepository
                    .findPricingSummary(barcodeRow.getProductId(), organizationId)
                    .orElse(null);
            if (pricing != null) {
                BigDecimal mrp = pricing.mrp();
                BigDecimal ourPrice = pricing.ourPrice() != null ? pricing.ourPrice() : mrp;
                if (config.showMrp() && mrp != null) {
                    mrpLine = "MRP: " + formatMoney(mrp);
                }
                if (config.showPrice() && ourPrice != null) {
                    priceLine = "Our Price: " + formatMoney(ourPrice);
                }
            }
        }

        return new PngBarcodeRenderer.Label(
                Code128Encoder.encode(barcodeRow.getBarcode()),
                organizationName,
                product.name(),
                barcodeRow.getBarcode(),
                mrpLine,
                priceLine
        );
    }

    private String formatMoney(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP).toPlainString();
    }

    private BarcodeDto.LabelConfigResponse response(
            Long organizationId, BarcodeRepository.BarcodeLabelConfig config) {
        return new BarcodeDto.LabelConfigResponse(
                organizationId,
                config.labelSize(),
                config.showOrganizationName(),
                config.showMrp(),
                config.showPrice());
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
