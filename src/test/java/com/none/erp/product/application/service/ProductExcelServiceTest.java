package com.none.erp.product.application.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.category.domain.model.Category;
import com.none.erp.category.domain.repository.CategoryRepository;
import com.none.erp.product.application.dto.ProductDto;
import com.none.erp.product.application.dto.ProductExcelDto;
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
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ProductExcelServiceTest {
    @Mock ProductRepository productRepository;
    @Mock BarcodeRepository barcodeRepository;
    @Mock CategoryRepository categoryRepository;
    @Mock ProductService productService;
    @Mock ProductImportRepository importRepository;

    private ProductExcelService service;

    @BeforeEach
    void setUp() {
        service = new ProductExcelService(productRepository, barcodeRepository, categoryRepository, productService,
                importRepository, new ObjectMapper(), null);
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
    void resolvesCategoryAndSubcategoryFromTenantScopedCodes() throws Exception {
        when(productRepository.existsBySku(anyString())).thenReturn(false);
        when(productRepository.findAllByOrganizationId(anyLong(), anyInt(), anyInt(), anyString(), any()))
                .thenReturn(List.of());
        Category category = new Category(10L, 42L, null, "GROC", "Grocery", true, 0L,
                OffsetDateTime.now(), OffsetDateTime.now());
        Category subcategory = new Category(11L, 42L, 10L, "RICE", "Rice", true, 0L,
                OffsetDateTime.now(), OffsetDateTime.now());
        when(categoryRepository.findByCodeAndOrganizationId("GROC", 42L)).thenReturn(Optional.of(category));
        when(categoryRepository.findByCodeAndOrganizationId("RICE", 42L)).thenReturn(Optional.of(subcategory));
        when(importRepository.createPreview(anyLong(), any(), anyString(), anyString(), anyString(), anyString(),
                anyInt(), anyInt(), anyInt(), anyInt(), any(), any())).thenReturn(10L);

        var response = service.preview(workbook(new String[]{"SKU-2", "Rice", "", "FOOD", "FALSE", "FALSE", "FALSE", "", "GROC", "", "RICE", ""}));

        var row = response.rows().getFirst();
        assertThat(row.categoryId()).isEqualTo(10L);
        assertThat(row.subcategoryId()).isEqualTo(11L);
        assertThat(row.classificationCategoryId()).isEqualTo(11L);
        assertThat(row.categoryStatus()).isEqualTo("ASSIGNED");
        assertThat(row.importable()).isTrue();
    }

    @Test
    void bulkAssignsExistingCategoryAndSubcategoryToSelectedPreviewRows() throws Exception {
        Category category = new Category(10L, 42L, null, "GROC", "Grocery", true, 0L,
                OffsetDateTime.now(), OffsetDateTime.now());
        Category subcategory = new Category(11L, 42L, 10L, "RICE", "Rice", true, 0L,
                OffsetDateTime.now(), OffsetDateTime.now());
        when(categoryRepository.findByIdAndOrganizationId(10L, 42L)).thenReturn(Optional.of(category));
        when(categoryRepository.findByIdAndOrganizationId(11L, 42L)).thenReturn(Optional.of(subcategory));
        var row = new ProductExcelDto.RowResult(2, "IMPORTABLE", "SKU-2", "Rice", null, "FOOD",
                false, false, false, null, List.of(), List.of());
        var preview = new ProductExcelDto.PreviewResponse(9L, "PREVIEWED", "hash", "token", 1, 1, 0, 0,
                List.of(row), List.of(), 0L);
        var mapper = new ObjectMapper();
        var batch = new ProductImportRepository.ImportBatch(9L, 42L, "products.xlsx", "hash", "token",
                "PREVIEWED", mapper.writeValueAsString(preview), 1, 1, 0, 0, 0, 0,
                OffsetDateTime.now().plusMinutes(10), 0L);
        when(importRepository.findByIdAndOrganizationId(9L, 42L)).thenReturn(Optional.of(batch));
        when(importRepository.updateCategoryAssignment(anyLong(), anyLong(), anyList(), anyLong(), anyString(), anyString(),
                anyLong(), anyString(), anyString(), anyLong(), anyString(), anyInt(), anyInt(), anyInt(), anyLong())).thenReturn(true);

        var updated = service.bulkAssignCategory(9L, new ProductExcelDto.BulkCategoryAssignmentRequest(
                List.of(2), 10L, 11L, 0L));

        assertThat(updated.previewVersion()).isEqualTo(1L);
        assertThat(updated.rows().getFirst().classificationCategoryId()).isEqualTo(11L);
        assertThat(updated.rows().getFirst().categoryStatus()).isEqualTo("ASSIGNED");
        verify(importRepository).updateCategoryAssignment(anyLong(), anyLong(), anyList(), anyLong(), anyString(), anyString(),
                anyLong(), anyString(), anyString(), anyLong(), anyString(), anyInt(), anyInt(), anyInt(), anyLong());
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
            String[] headers = {"SKU", "Name", "Description", "Product Type", "Track Batch", "Track Serial", "Track Expiry", "Manual Barcode",
                    "Category Code", "Category Name", "Subcategory Code", "Subcategory Name"};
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
