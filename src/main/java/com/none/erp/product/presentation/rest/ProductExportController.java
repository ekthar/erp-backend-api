package com.none.erp.product.presentation.rest;

import com.none.erp.product.application.service.ProductExcelExportService;
import com.none.erp.shared.infrastructure.constant.ExcelMediaType;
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
@RequestMapping("/api/v1/products")
@Tag(name = "Product Export", description = "Product catalog Excel export")
public class ProductExportController {

    private final ProductExcelExportService exportService;

    public ProductExportController(ProductExcelExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('products:export')")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(ExcelMediaType.XLSX));
        headers.setContentDisposition(ContentDisposition.attachment().filename("products.xlsx").build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(exportService.export(search, active));
    }
}
