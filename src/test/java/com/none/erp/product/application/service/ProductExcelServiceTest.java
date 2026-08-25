package com.none.erp.product.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.product.application.dto.ProductDto;
import com.none.erp.product.domain.repository.ProductImportRepository;
import com.none.erp.product.domain.repository.ProductRepository;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductExcelServiceTest {
    @Mock ProductRepository productRepository;
    @Mock BarcodeRepository barcodeRepository;
    @Mock ProductService productService;
    @Mock ProductImportRepository importRepository;

    private ProductExcelService service;

    @BeforeEach
    void setUp() {
        service = new ProductExcelService(productRepository, barcodeRepository, productService,
                importRepository, new ObjectMapper());
        CurrentUserContext.set(7L, 42L, List.of("PRODUCT_MANAGER"));
    }

    @AfterEach
    void tearDown() {
        CurrentUserContext.clear();
    }

    @Test
    void previewsValidRowsAndNormalizesProductType() throws Exception {
        when(productRepository.existsBySku(anyString())).thenReturn(false);
        when(productRepository.findAllByOrganizationId(anyLong(), anyInt(), anyInt(), anyString(), any()))
                .thenReturn(List.of());
        when(barcodeRepository.existsByValue(anyString())).thenReturn(false);
        when(importRepository.createPreview(anyLong(), any(), anyString(), anyString(), anyString(), anyString(),
                anyInt(), anyInt(), anyInt(), anyInt(), any(), any()))
                .thenReturn(9L);

        var response = service.preview(workbook(
                new String[]{"SKU-1", " Rice ", "Food", " grocery ", "TRUE", "FALSE", "FALSE", "0123"}));

        assertThat(response.importBatchId()).isEqualTo(9L);
        assertThat(response.importableRows()).isEqualTo(1);
        assertThat(response.rejectedRows()).isZero();
        assertThat(response.rows().getFirst().productType()).isEqualTo("GROCERY");
        assertThat(response.rows().getFirst().manualBarcode()).isEqualTo("0123");
    }

    @Test
    void rejectsDuplicateSkuRowsWithoutWritingProducts() throws Exception {
        when(productRepository.existsBySku(anyString())).thenReturn(false);
        when(productRepository.findAllByOrganizationId(anyLong(), anyInt(), anyInt(), anyString(), any()))
                .thenReturn(List.of());
        when(importRepository.createPreview(anyLong(), any(), anyString(), anyString(), anyString(), anyString(),
                anyInt(), anyInt(), anyInt(), anyInt(), any(), any()))
                .thenReturn(9L);

        var response = service.preview(workbook(
                new String[]{"SKU-1", "Rice A", "", "FOOD", "FALSE", "FALSE", "FALSE", ""},
                new String[]{"SKU-1", "Rice B", "", "FOOD", "FALSE", "FALSE", "FALSE", ""}));

        assertThat(response.importableRows()).isZero();
        assertThat(response.rejectedRows()).isEqualTo(2);
        assertThat(response.duplicateGroups()).anyMatch(group -> "DUPLICATE_SKU".equals(group.type()));
        verify(productService, never()).createProduct(any(ProductDto.CreateProductRequest.class));
    }

    @Test
    void commitRequiresExplicitConfirmation() {
        assertThatThrownBy(() -> service.commit(9L, false, "token"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("confirmation");
    }

    private MockMultipartFile workbook(String[]... rows) throws Exception {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Products");
            String[] headers = {"SKU", "Name", "Description", "Product Type", "Track Batch", "Track Serial", "Track Expiry", "Manual Barcode"};
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            for (int r = 0; r < rows.length; r++) {
                Row row = sheet.createRow(r + 1);
                for (int c = 0; c < rows[r].length; c++) row.createCell(c).setCellValue(rows[r][c]);
            }
            workbook.write(output);
            return new MockMultipartFile("file", "products.xlsx", ProductExcelService.XLSX_CONTENT_TYPE, output.toByteArray());
        }
    }
}
