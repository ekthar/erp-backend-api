package com.none.erp.barcode.presentation.rest;

import com.none.erp.barcode.application.dto.BarcodeDto;
import com.none.erp.barcode.application.service.BarcodeLabelService;
import com.none.erp.barcode.application.service.BarcodeService;
import com.none.erp.shared.infrastructure.cache.ProductLookupCache;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/barcodes")
@Tag(name = "Barcodes", description = "Endpoints for managing optional manual and generated product barcodes")
public class BarcodeController {

    private final BarcodeService barcodeService;
    private final BarcodeLabelService barcodeLabelService;
    private final ProductLookupCache productLookupCache;

    public BarcodeController(BarcodeService barcodeService,
                             BarcodeLabelService barcodeLabelService,
                             ProductLookupCache productLookupCache) {
        this.barcodeService = barcodeService;
        this.barcodeLabelService = barcodeLabelService;
        this.productLookupCache = productLookupCache;
    }

    @GetMapping("/lookup")
    @PreAuthorize("hasAuthority('barcodes:lookup')")
    public ResponseEntity<BarcodeDto.BarcodeLookupResponse> lookup(
            @RequestParam String barcode
    ) {
        // POS hot path: read-through Redis cache (fail-open on Redis errors). Invalidation
        // is version-key based — ProductLookupCache.bumpVersion is called on every
        // product/barcode write for the org.
        return ResponseEntity.ok(productLookupCache.get(
                CurrentUserContext.getEffectiveOrganizationId(),
                barcode,
                BarcodeDto.BarcodeLookupResponse.class,
                () -> barcodeService.lookup(barcode)));
    }

    @GetMapping("/products/{productId}")
    @PreAuthorize("hasAuthority('barcodes:read')")
    public ResponseEntity<List<BarcodeDto.BarcodeResponse>> getProductBarcodes(
            @PathVariable Long productId
    ) {
        return ResponseEntity.ok(barcodeService.getProductBarcodes(productId));
    }

    @PutMapping("/products/{productId}/manual")
    @PreAuthorize("hasAuthority('barcodes:update')")
    public ResponseEntity<List<BarcodeDto.BarcodeResponse>> replaceManualBarcode(
            @PathVariable Long productId,
            @Valid @RequestBody BarcodeDto.ManualBarcodeRequest request
    ) {
        return ResponseEntity.ok(barcodeService.replaceManualBarcode(productId, request));
    }

    @PostMapping(
            value = "/labels",
            consumes = MediaType.APPLICATION_JSON_VALUE,
            produces = MediaType.IMAGE_PNG_VALUE
    )
    @PreAuthorize("hasAuthority('barcodes:print')")
    public ResponseEntity<byte[]> printLabels(
            @Valid @RequestBody BarcodeDto.LabelPrintRequest request
    ) {
        return attachment("barcode-labels.png", barcodeLabelService.printLabels(request));
    }

    @GetMapping(value = "/labels/preview", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("hasAuthority('barcodes:print')")
    public ResponseEntity<byte[]> previewLabel(@RequestParam String barcode) {
        return attachment("barcode-label.png", barcodeLabelService.previewLabel(barcode));
    }

    @GetMapping("/labels/config")
    @PreAuthorize("hasAuthority('barcodes:configure')")
    public ResponseEntity<BarcodeDto.LabelConfigResponse> getLabelConfig() {
        return ResponseEntity.ok(barcodeLabelService.getLabelConfig());
    }

    @PutMapping("/labels/config")
    @PreAuthorize("hasAuthority('barcodes:configure')")
    public ResponseEntity<BarcodeDto.LabelConfigResponse> updateLabelConfig(
            @Valid @RequestBody BarcodeDto.LabelConfigRequest request) {
        return ResponseEntity.ok(barcodeLabelService.updateLabelConfig(request));
    }

    private ResponseEntity<byte[]> attachment(String filename, byte[] content) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.IMAGE_PNG);
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(content);
    }
}
