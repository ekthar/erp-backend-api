package com.none.erp.purchasing.presentation.rest;

import com.none.erp.product.application.service.ProductExcelService;
import com.none.erp.purchasing.application.service.PurchasingExcelExportService;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/purchasing")
@Tag(name = "Purchasing Excel", description = "Purchasing Excel exports")
public class PurchasingExcelExportController {
    private final PurchasingExcelExportService service;

    public PurchasingExcelExportController(PurchasingExcelExportService service) {
        this.service = service;
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('purchase-orders:export')")
    public ResponseEntity<byte[]> exportAll(
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) String status) {
        return attachment("purchasing.xlsx", service.exportAll(storeId, supplierId, status));
    }

    @GetMapping("/purchase-orders/export")
    @PreAuthorize("hasAuthority('purchase-orders:export')")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) Long storeId,
            @RequestParam(required = false) Long supplierId,
            @RequestParam(required = false) String status) {
        byte[] workbook = service.export(storeId, supplierId, status);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(ProductExcelService.XLSX_CONTENT_TYPE));
        headers.setContentDisposition(ContentDisposition.attachment().filename("purchase-orders.xlsx").build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(workbook);
    }

    private ResponseEntity<byte[]> attachment(String filename, byte[] workbook) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(ProductExcelService.XLSX_CONTENT_TYPE));
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(workbook);
    }
}
