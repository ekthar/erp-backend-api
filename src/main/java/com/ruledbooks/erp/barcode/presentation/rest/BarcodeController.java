package com.ruledbooks.erp.barcode.presentation.rest;

import com.ruledbooks.erp.barcode.application.dto.BarcodeDto;
import com.ruledbooks.erp.barcode.application.service.BarcodeService;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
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

    public BarcodeController(BarcodeService barcodeService) {
        this.barcodeService = barcodeService;
    }

    @GetMapping("/lookup")
    @PreAuthorize("hasAuthority('barcodes:lookup')")
    public ResponseEntity<BarcodeDto.BarcodeLookupResponse> lookup(
            @RequestParam String barcode
    ) {
        return ResponseEntity.ok(barcodeService.lookup(barcode));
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
}
