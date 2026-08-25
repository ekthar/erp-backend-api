package com.none.erp.product.presentation.rest;

import com.none.erp.product.application.dto.ProductExcelDto;
import com.none.erp.product.application.service.ProductExcelExportService;
import com.none.erp.product.application.service.ProductExcelService;
import com.none.erp.shared.infrastructure.constant.ExcelMediaType;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/products")
@Tag(name = "Product Excel", description = "Product Excel import and export")
public class ProductExcelController {
    private final ProductExcelService excelService;
    private final ProductExcelExportService exportService;

    public ProductExcelController(ProductExcelService excelService, ProductExcelExportService exportService) {
        this.excelService = excelService;
        this.exportService = exportService;
    }

    @GetMapping("/import/template")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<byte[]> template() {
        return attachment("product-import-template.xlsx", excelService.template());
    }

    @PostMapping(value = "/import/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<ProductExcelDto.PreviewResponse> preview(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(excelService.preview(file));
    }

    @GetMapping("/import/{id}")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<ProductExcelDto.PreviewResponse> getPreview(@PathVariable Long id) {
        return ResponseEntity.ok(excelService.getPreview(id));
    }

    @GetMapping("/import/{id}/rows")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<ProductExcelDto.PreviewResponse> queryRows(
            @PathVariable Long id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String sku,
            @RequestParam(required = false) String name,
            @RequestParam(required = false) String categoryStatus,
            @RequestParam(defaultValue = "rowNumber") String sortBy,
            @RequestParam(defaultValue = "asc") String direction) {
        return ResponseEntity.ok(excelService.queryRows(id,
                new ProductExcelDto.PreviewQuery(page, size, status, sku, name, categoryStatus, sortBy, direction)));
    }

    @PatchMapping("/import/{id}/rows/category")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<ProductExcelDto.PreviewResponse> assignCategory(
            @PathVariable Long id,
            @RequestBody ProductExcelDto.BulkCategoryAssignmentRequest request) {
        return ResponseEntity.ok(excelService.bulkAssignCategory(id, request));
    }

    @GetMapping("/import/{id}/errors")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<byte[]> errors(@PathVariable Long id) {
        return attachment("product-import-validation-results.xlsx", excelService.errorWorkbook(id));
    }

    @PostMapping("/import/{id}/commit")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<ProductExcelDto.CommitResponse> commit(
            @PathVariable Long id,
            @RequestParam boolean confirm,
            @RequestParam String commitToken) {
        return ResponseEntity.ok(excelService.commit(id, confirm, commitToken));
    }

    @GetMapping("/export")
    @PreAuthorize("hasAuthority('products:export')")
    public ResponseEntity<byte[]> export(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) Boolean active) {
        return attachment("products.xlsx", exportService.export(search, active));
    }

    private ResponseEntity<byte[]> attachment(String filename, byte[] content) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(ExcelMediaType.XLSX));
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(content);
    }
}
