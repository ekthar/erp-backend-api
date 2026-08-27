package com.none.erp.product.application.service;

import com.none.erp.TestcontainersConfiguration;
import com.none.erp.product.application.dto.ProductExcelDto;
import com.none.erp.product.domain.repository.ProductRepository;
import com.none.erp.shared.infrastructure.constant.ExcelMediaType;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
class ProductImportCommitIntegrationTest {
    private static final String SKU_PREFIX = "CI-IMPORT-";
    private static final String FILENAME_PREFIX = "ci-import-test";

    @Autowired
    private ProductExcelService excelService;

    @Autowired
    private ProductRepository productRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private Long organizationId;
    private Long userId;

    @DynamicPropertySource
    static void registerTestProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> UUID.randomUUID() + UUID.randomUUID().toString());
    }

    @BeforeEach
    void resolveTenantContext() {
        List<Long> orgs = jdbcTemplate.queryForList("SELECT id FROM organizations ORDER BY id LIMIT 1", Long.class);
        List<Long> users = jdbcTemplate.queryForList("SELECT id FROM users ORDER BY id LIMIT 1", Long.class);
        org.junit.jupiter.api.Assumptions.assumeTrue(!orgs.isEmpty(), "No organization seeded");
        org.junit.jupiter.api.Assumptions.assumeTrue(!users.isEmpty(), "No user seeded");
        organizationId = orgs.getFirst();
        userId = users.getFirst();
        CurrentUserContext.set(userId, organizationId, List.of("PRODUCT_MANAGER"));
    }

    @AfterEach
    void cleanUp() {
        CurrentUserContext.clear();
        jdbcTemplate.update("DELETE FROM product_barcodes WHERE product_id IN " +
                "(SELECT id FROM products WHERE sku LIKE ?)", SKU_PREFIX + "%");
        jdbcTemplate.update("DELETE FROM products WHERE sku LIKE ?", SKU_PREFIX + "%");
        jdbcTemplate.update("DELETE FROM product_import_batches WHERE original_filename LIKE ?", FILENAME_PREFIX + "%");
    }

    @Test
    void concurrentCommitsWithSameSkuImportExactlyOneRow() throws Exception {
        String sku = SKU_PREFIX + UUID.randomUUID().toString().substring(0, 8);
        var first = excelService.preview(workbook(sku));
        var second = excelService.preview(workbook(sku));

        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Future<ProductExcelDto.CommitResponse> firstCommit = executor.submit(() -> commit(first));
            Future<ProductExcelDto.CommitResponse> secondCommit = executor.submit(() -> commit(second));
            var firstResult = firstCommit.get(60, TimeUnit.SECONDS);
            var secondResult = secondCommit.get(60, TimeUnit.SECONDS);

            assertEquals("COMMITTED", firstResult.status());
            assertEquals("COMMITTED", secondResult.status());
            assertEquals(1, firstResult.committedRows() + secondResult.committedRows(),
                    "Exactly one of two concurrent imports may win the unique SKU");
            assertEquals(1, firstResult.skippedRows() + secondResult.skippedRows());
        }
        assertThat(productRepository.existsBySku(sku)).isTrue();

        Integer imported = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM product_import_rows WHERE import_batch_id IN (?, ?) AND outcome_status = 'IMPORTED'",
                Integer.class, first.importBatchId(), second.importBatchId());
        Integer skippedConflicts = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM product_import_rows WHERE import_batch_id IN (?, ?) AND outcome_status = 'SKIPPED'",
                Integer.class, first.importBatchId(), second.importBatchId());
        assertEquals(1, imported);
        assertEquals(1, skippedConflicts);
    }

    @Test
    void persistedPreviewJsonDoesNotContainRawCommitToken() {
        var response = excelService.preview(workbook(SKU_PREFIX + UUID.randomUUID().toString().substring(0, 8)));

        String storedJson = jdbcTemplate.queryForObject(
                "SELECT preview_json FROM product_import_batches WHERE id = ?",
                String.class, response.importBatchId());

        assertThat(storedJson).doesNotContain(response.commitToken());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT (preview_json::jsonb ->> 'commitToken') IS NULL FROM product_import_batches WHERE id = ?",
                Boolean.class, response.importBatchId())).isTrue();
    }

    private ProductExcelDto.CommitResponse commit(ProductExcelDto.PreviewResponse preview) {
        CurrentUserContext.set(userId, organizationId, List.of("PRODUCT_MANAGER"));
        try {
            return excelService.commit(preview.importBatchId(), true, preview.commitToken());
        } finally {
            CurrentUserContext.clear();
        }
    }

    private org.springframework.mock.web.MockMultipartFile workbook(String sku) {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            var sheet = workbook.createSheet("Products");
            String[] headers = {"SKU", "Name", "Description", "Product Type", "Track Batch", "Track Serial", "Track Expiry"};
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) header.createCell(i).setCellValue(headers[i]);
            Row row = sheet.createRow(1);
            row.createCell(0).setCellValue(sku);
            row.createCell(1).setCellValue("Concurrency Fixture");
            row.createCell(2).setCellValue("");
            row.createCell(3).setCellValue("FOOD");
            row.createCell(4).setCellValue("FALSE");
            row.createCell(5).setCellValue("FALSE");
            row.createCell(6).setCellValue("FALSE");
            workbook.write(output);
            return new org.springframework.mock.web.MockMultipartFile("file", FILENAME_PREFIX + "-" + sku + ".xlsx",
                    ExcelMediaType.XLSX, output.toByteArray());
        } catch (Exception exception) {
            throw new IllegalStateException(exception);
        }
    }
}
