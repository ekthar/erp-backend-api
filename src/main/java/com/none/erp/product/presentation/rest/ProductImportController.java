package com.none.erp.product.presentation.rest;

import com.none.erp.product.application.dto.ProductExcelDto;
import com.none.erp.product.application.service.ProductExcelService;
import com.none.erp.shared.infrastructure.constant.ExcelMediaType;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/products/import")
@Tag(name = "Product Import", description = "Product Excel import workflow")
public class ProductImportController {

    private final ProductExcelService excelService;

    public ProductImportController(ProductExcelService excelService) {
        this.excelService = excelService;
    }

    @GetMapping("/template")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<byte[]> template() {
        return attachment("product-import-template.xlsx", excelService.template());
    }

    @PostMapping(value = "/preview", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<ProductExcelDto.PreviewResponse> preview(@RequestPart("file") MultipartFile file) {
        return ResponseEntity.ok(excelService.preview(file));
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<ProductExcelDto.PreviewResponse> getPreview(@PathVariable Long id) {
        return ResponseEntity.ok(excelService.getPreview(id));
    }

    @PostMapping("/{id}/commit")
    @PreAuthorize("hasAuthority('products:import')")
    public ResponseEntity<ProductExcelDto.CommitResponse> commit(
            @PathVariable Long id,
            @RequestParam boolean confirm,
            @RequestParam String commitToken) {
        return ResponseEntity.ok(excelService.commit(id, confirm, commitToken));
    }

    private ResponseEntity<byte[]> attachment(String filename, byte[] content) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(ExcelMediaType.XLSX));
        headers.setContentDisposition(ContentDisposition.attachment().filename(filename).build());
        headers.setCacheControl("no-store");
        return ResponseEntity.ok().headers(headers).body(content);
    }
}
