package com.none.erp.product.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.product.application.dto.ProductDto;
import com.none.erp.product.application.dto.ProductExcelDto;
import com.none.erp.product.domain.exception.ProductExcelImportExceptions;
import com.none.erp.product.domain.repository.ProductImportRepository;
import com.none.erp.product.domain.repository.ProductRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

@Service
public class ProductExcelService {
    public static final String XLSX_CONTENT_TYPE = "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
    private static final int MAX_ROWS = 5_000;
    private static final int EXPECTED_COLUMNS = 8;
    private static final List<String> HEADERS = List.of(
            "SKU", "Name", "Description", "Product Type", "Track Batch", "Track Serial", "Track Expiry", "Manual Barcode");

    private final ProductRepository productRepository;
    private final BarcodeRepository barcodeRepository;
    private final ProductService productService;
    private final ProductImportRepository importRepository;
    private final ObjectMapper objectMapper;
    private final DataFormatter formatter = new DataFormatter(Locale.ROOT);

    public ProductExcelService(ProductRepository productRepository,
                               BarcodeRepository barcodeRepository,
                               ProductService productService,
                               ProductImportRepository importRepository,
                               ObjectMapper objectMapper) {
        this.productRepository = productRepository;
        this.barcodeRepository = barcodeRepository;
        this.productService = productService;
        this.importRepository = importRepository;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public ProductExcelDto.PreviewResponse preview(MultipartFile file) {
        Long organizationId = requiredOrganizationId();
        validateUpload(file);
        String hash = sha256(file);
        List<ProductExcelDto.RowResult> rows = parseAndValidate(file, organizationId);
        List<ProductExcelDto.DuplicateGroup> groups = duplicateGroups(rows);
        int importable = (int) rows.stream().filter(ProductExcelDto.RowResult::importable).count();
        int warnings = (int) rows.stream().filter(row -> !row.warnings().isEmpty()).count();
        int rejected = rows.size() - importable;
        ProductExcelDto.PreviewResponse response = new ProductExcelDto.PreviewResponse(
                null, "PREVIEWED", hash, rows.size(), importable, warnings, rejected, rows, groups);
        try {
            Long id = importRepository.createPreview(
                    organizationId,
                    CurrentUserContext.getCurrentUserId().orElse(null),
                    safeFilename(file.getOriginalFilename()),
                    hash,
                    objectMapper.writeValueAsString(response),
                    rows.size(), importable, warnings, rejected, OffsetDateTime.now());
            return response.withImportBatchId(id);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to store product import preview", exception);
        }
    }

    @Transactional(readOnly = true)
    public ProductExcelDto.PreviewResponse getPreview(Long id) {
        Long organizationId = requiredOrganizationId();
        ProductImportRepository.ImportBatch batch = importRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new ProductExcelImportExceptions.ImportNotFound(id));
        try {
            ProductExcelDto.PreviewResponse response = objectMapper.readValue(batch.previewJson(), ProductExcelDto.PreviewResponse.class);
            return response.withImportBatchId(batch.id());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to read product import preview", exception);
        }
    }

    @Transactional
    public ProductExcelDto.CommitResponse commit(Long id, boolean confirm) {
        if (!confirm) {
            throw new IllegalArgumentException("Import confirmation is required");
        }
        Long organizationId = requiredOrganizationId();
        ProductImportRepository.ImportBatch batch = importRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new ProductExcelImportExceptions.ImportNotFound(id));
        if ("COMMITTED".equals(batch.status())) {
            return new ProductExcelDto.CommitResponse(id, batch.status(), batch.committedRows(), batch.skippedRows(),
                    "Import was already committed");
        }
        if (!"PREVIEWED".equals(batch.status())) {
            throw new ProductExcelImportExceptions.ImportNotCommitable(id, batch.status());
        }

        ProductExcelDto.PreviewResponse preview = readPreview(batch);
        int committed = 0;
        int skipped = 0;
        for (ProductExcelDto.RowResult row : preview.rows()) {
            if (!row.importable()) {
                skipped++;
                continue;
            }
            // Recheck conflicts at commit time. PostgreSQL constraints remain authoritative for races.
            if (productRepository.existsBySku(row.sku())
                    || (row.manualBarcode() != null
                    && barcodeRepository.existsByValue(row.manualBarcode()))) {
                skipped++;
                continue;
            }
            productService.createProduct(new ProductDto.CreateProductRequest(
                    row.sku(), row.name(), row.description(), row.productType(),
                    row.trackBatch(), row.trackSerial(), row.trackExpiry(), row.manualBarcode()));
            committed++;
        }
        if (!importRepository.markCommitted(id, organizationId, committed, skipped, OffsetDateTime.now())) {
            throw new ProductExcelImportExceptions.ImportNotCommitable(id, "CONCURRENT_UPDATE");
        }
        return new ProductExcelDto.CommitResponse(id, "COMMITTED", committed, skipped,
                "Valid product rows were imported; existing and invalid rows were left unchanged");
    }

    public byte[] template() {
        try (Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet products = workbook.createSheet("Products");
            Row header = products.createRow(0);
            for (int i = 0; i < HEADERS.size(); i++) {
                header.createCell(i, CellType.STRING).setCellValue(HEADERS.get(i));
            }
            Sheet help = workbook.createSheet("Instructions");
            String[][] instructions = {
                    {"Column", "Rule"},
                    {"SKU", "Required; maximum 50 characters; must be unique"},
                    {"Name", "Required; maximum 200 characters"},
                    {"Description", "Optional; maximum 5000 characters"},
                    {"Product Type", "Required; stored in uppercase"},
                    {"Track Batch / Serial / Expiry", "Optional; use TRUE or FALSE"},
                    {"Manual Barcode", "Optional; must be unique; AUTO barcode is always generated"}
            };
            for (int r = 0; r < instructions.length; r++) {
                Row row = help.createRow(r);
                for (int c = 0; c < instructions[r].length; c++) {
                    row.createCell(c, CellType.STRING).setCellValue(instructions[r][c]);
                }
            }
            products.createFreezePane(0, 1);
            products.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, 0, 0, HEADERS.size() - 1));
            for (int i = 0; i < HEADERS.size(); i++) {
                products.autoSizeColumn(i);
            }
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to generate product import template", exception);
        }
    }

    private List<ProductExcelDto.RowResult> parseAndValidate(MultipartFile file, Long organizationId) {
        try (Workbook workbook = WorkbookFactory.create(new ByteArrayInputStream(file.getBytes()))) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new ProductExcelImportExceptions.InvalidWorkbook("Workbook does not contain a sheet");
            }
            Sheet sheet = workbook.getSheetAt(0);
            validateHeaders(sheet.getRow(0));
            List<ProductExcelDto.RowResult> rows = new ArrayList<>();
            int nonEmptyRows = 0;
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (isEmpty(row)) {
                    continue;
                }
                nonEmptyRows++;
                if (nonEmptyRows > MAX_ROWS) {
                    throw new ProductExcelImportExceptions.InvalidWorkbook("Workbook exceeds the maximum of " + MAX_ROWS + " product rows");
                }
                rows.add(validateRow(row, organizationId));
            }
            return applyDuplicateRules(rows);
        } catch (ProductExcelImportExceptions.InvalidWorkbook exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ProductExcelImportExceptions.InvalidWorkbook("Unable to read a valid .xlsx workbook");
        }
    }

    private ProductExcelDto.RowResult validateRow(Row row, Long organizationId) {
        int rowNumber = row.getRowNum() + 1;
        List<ProductExcelDto.RowIssue> errors = new ArrayList<>();
        List<ProductExcelDto.RowIssue> warnings = new ArrayList<>();
        String sku = text(row.getCell(0), rowNumber, "SKU", errors);
        String name = text(row.getCell(1), rowNumber, "Name", errors);
        String description = nullableText(row.getCell(2), rowNumber, "Description", errors);
        String productType = text(row.getCell(3), rowNumber, "Product Type", errors);
        Boolean trackBatch = bool(row.getCell(4), rowNumber, "Track Batch", errors);
        Boolean trackSerial = bool(row.getCell(5), rowNumber, "Track Serial", errors);
        Boolean trackExpiry = bool(row.getCell(6), rowNumber, "Track Expiry", errors);
        String manualBarcode = nullableText(row.getCell(7), rowNumber, "Manual Barcode", errors);

        length(sku, 50, rowNumber, "SKU", errors);
        length(name, 200, rowNumber, "Name", errors);
        length(description, 5000, rowNumber, "Description", errors);
        length(productType, 30, rowNumber, "Product Type", errors);
        length(manualBarcode, 100, rowNumber, "Manual Barcode", errors);
        if (productType != null) {
            productType = productType.toUpperCase(Locale.ROOT);
        }
        if (sku != null && productRepository.existsBySku(sku)) {
            errors.add(issue(rowNumber, "SKU", "SKU_ALREADY_EXISTS", "SKU already exists; existing product will not be changed"));
        }
        if (manualBarcode != null && barcodeRepository.existsByValue(manualBarcode)) {
            errors.add(issue(rowNumber, "Manual Barcode", "BARCODE_ALREADY_EXISTS", "Manual barcode already belongs to a product"));
        }
        if (name != null && productRepository.findAllByOrganizationId(organizationId, 1, 0, name, null).stream()
                .anyMatch(product -> product.getName().equalsIgnoreCase(name))) {
            warnings.add(issue(rowNumber, "Name", "POSSIBLE_DUPLICATE_NAME", "A product with the same name already exists"));
        }
        String status = errors.isEmpty()
                ? (warnings.isEmpty() ? "IMPORTABLE" : "IMPORTABLE_WITH_WARNING")
                : "REJECTED";
        return new ProductExcelDto.RowResult(rowNumber, status, sku, name, description, productType,
                Boolean.FALSE.equals(trackBatch) ? false : trackBatch,
                Boolean.FALSE.equals(trackSerial) ? false : trackSerial,
                Boolean.FALSE.equals(trackExpiry) ? false : trackExpiry,
                manualBarcode, List.copyOf(errors), List.copyOf(warnings));
    }

    private List<ProductExcelDto.RowResult> applyDuplicateRules(List<ProductExcelDto.RowResult> rows) {
        Map<String, List<ProductExcelDto.RowResult>> skuGroups = rows.stream().filter(row -> row.sku() != null)
                .collect(Collectors.groupingBy(row -> row.sku().toLowerCase(Locale.ROOT), LinkedHashMap::new, Collectors.toList()));
        Map<String, List<ProductExcelDto.RowResult>> barcodeGroups = rows.stream().filter(row -> row.manualBarcode() != null)
                .collect(Collectors.groupingBy(row -> row.manualBarcode().toLowerCase(Locale.ROOT), LinkedHashMap::new, Collectors.toList()));
        List<ProductExcelDto.RowResult> changed = new ArrayList<>();
        for (ProductExcelDto.RowResult row : rows) {
            List<ProductExcelDto.RowIssue> errors = new ArrayList<>(row.errors());
            if (skuGroups.getOrDefault(row.sku() == null ? "" : row.sku().toLowerCase(Locale.ROOT), List.of()).size() > 1) {
                errors.add(issue(row.rowNumber(), "SKU", "DUPLICATE_SKU_IN_FILE", "SKU occurs more than once in this workbook"));
            }
            if (row.manualBarcode() != null && barcodeGroups.getOrDefault(row.manualBarcode().toLowerCase(Locale.ROOT), List.of()).size() > 1) {
                errors.add(issue(row.rowNumber(), "Manual Barcode", "DUPLICATE_BARCODE_IN_FILE", "Manual barcode occurs more than once in this workbook"));
            }
            String status = errors.isEmpty()
                    ? (row.warnings().isEmpty() ? "IMPORTABLE" : "IMPORTABLE_WITH_WARNING")
                    : "REJECTED";
            changed.add(new ProductExcelDto.RowResult(row.rowNumber(), status, row.sku(), row.name(), row.description(),
                    row.productType(), row.trackBatch(), row.trackSerial(), row.trackExpiry(), row.manualBarcode(),
                    List.copyOf(errors), row.warnings()));
        }
        return changed;
    }

    private List<ProductExcelDto.DuplicateGroup> duplicateGroups(List<ProductExcelDto.RowResult> rows) {
        List<ProductExcelDto.DuplicateGroup> groups = new ArrayList<>();
        addGroups(groups, rows, "DUPLICATE_SKU", rows.stream().filter(row -> row.sku() != null)
                .collect(Collectors.groupingBy(row -> row.sku().toLowerCase(Locale.ROOT), LinkedHashMap::new, Collectors.toList())));
        addGroups(groups, rows, "DUPLICATE_BARCODE", rows.stream().filter(row -> row.manualBarcode() != null)
                .collect(Collectors.groupingBy(row -> row.manualBarcode().toLowerCase(Locale.ROOT), LinkedHashMap::new, Collectors.toList())));
        addGroups(groups, rows, "POSSIBLE_DUPLICATE_NAME", rows.stream().filter(row -> row.name() != null)
                .collect(Collectors.groupingBy(row -> row.name().toLowerCase(Locale.ROOT), LinkedHashMap::new, Collectors.toList())));
        return groups;
    }

    private void addGroups(List<ProductExcelDto.DuplicateGroup> target, List<ProductExcelDto.RowResult> rows,
                           String type, Map<String, List<ProductExcelDto.RowResult>> grouped) {
        grouped.forEach((value, members) -> {
            if (members.size() > 1) {
                target.add(new ProductExcelDto.DuplicateGroup(type, value,
                        members.stream().map(ProductExcelDto.RowResult::rowNumber).toList()));
            }
        });
    }

    private String text(Cell cell, int row, String column, List<ProductExcelDto.RowIssue> errors) {
        if (cell != null && cell.getCellType() == CellType.FORMULA) {
            errors.add(issue(row, column, "FORMULA_CELL_NOT_ALLOWED", "Formula cells are not accepted"));
            return null;
        }
        String value = cell == null ? null : formatter.formatCellValue(cell).trim();
        if (value == null || value.isBlank()) {
            errors.add(issue(row, column, "REQUIRED_VALUE_MISSING", column + " is required"));
            return null;
        }
        return value;
    }

    private String nullableText(Cell cell, int row, String column, List<ProductExcelDto.RowIssue> errors) {
        if (cell != null && cell.getCellType() == CellType.FORMULA) {
            errors.add(issue(row, column, "FORMULA_CELL_NOT_ALLOWED", "Formula cells are not accepted"));
            return null;
        }
        String value = cell == null ? null : formatter.formatCellValue(cell).trim();
        return value == null || value.isBlank() ? null : value;
    }

    private Boolean bool(Cell cell, int row, String column, List<ProductExcelDto.RowIssue> errors) {
        if (cell == null || cell.getCellType() == CellType.BLANK) {
            return false;
        }
        if (cell.getCellType() == CellType.FORMULA) {
            errors.add(issue(row, column, "FORMULA_CELL_NOT_ALLOWED", "Formula cells are not accepted"));
            return false;
        }
        String value = formatter.formatCellValue(cell).trim().toUpperCase(Locale.ROOT);
        if ("TRUE".equals(value)) return true;
        if ("FALSE".equals(value)) return false;
        errors.add(issue(row, column, "INVALID_BOOLEAN", "Use TRUE or FALSE"));
        return false;
    }

    private void length(String value, int max, int row, String column, List<ProductExcelDto.RowIssue> errors) {
        if (value != null && value.length() > max) {
            errors.add(issue(row, column, "VALUE_TOO_LONG", column + " exceeds maximum length " + max));
        }
    }

    private ProductExcelDto.RowIssue issue(int row, String column, String code, String message) {
        return new ProductExcelDto.RowIssue(row, column, code, message);
    }

    private void validateHeaders(Row header) {
        if (header == null || header.getLastCellNum() < EXPECTED_COLUMNS) {
            throw new ProductExcelImportExceptions.InvalidWorkbook("The workbook is missing required product headers");
        }
        for (int i = 0; i < HEADERS.size(); i++) {
            String actual = formatter.formatCellValue(header.getCell(i)).trim();
            if (!HEADERS.get(i).equalsIgnoreCase(actual)) {
                throw new ProductExcelImportExceptions.InvalidWorkbook("Expected column " + HEADERS.get(i) + " at position " + (i + 1));
            }
        }
    }

    private boolean isEmpty(Row row) {
        if (row == null) return true;
        for (int i = 0; i < HEADERS.size(); i++) {
            Cell cell = row.getCell(i);
            if (cell != null && cell.getCellType() != CellType.BLANK && !formatter.formatCellValue(cell).isBlank()) return false;
        }
        return true;
    }

    private void validateUpload(MultipartFile file) {
        if (file == null || file.isEmpty()) throw new ProductExcelImportExceptions.InvalidWorkbook("Workbook must not be empty");
        if (file.getSize() > 10_000_000L) throw new ProductExcelImportExceptions.InvalidWorkbook("Workbook exceeds the 10 MB limit");
        String name = safeFilename(file.getOriginalFilename()).toLowerCase(Locale.ROOT);
        if (!name.endsWith(".xlsx")) throw new ProductExcelImportExceptions.InvalidWorkbook("Only .xlsx workbooks are supported");
    }

    private String sha256(MultipartFile file) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(file.getBytes());
            StringBuilder result = new StringBuilder();
            for (byte value : digest) result.append(String.format("%02x", value));
            return result.toString();
        } catch (NoSuchAlgorithmException | IOException exception) {
            throw new IllegalStateException("Unable to hash product workbook", exception);
        }
    }

    private ProductExcelDto.PreviewResponse readPreview(ProductImportRepository.ImportBatch batch) {
        try {
            return objectMapper.readValue(batch.previewJson(), ProductExcelDto.PreviewResponse.class)
                    .withImportBatchId(batch.id());
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to read product import preview", exception);
        }
    }

    private Long requiredOrganizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private String safeFilename(String filename) {
        if (filename == null || filename.isBlank()) return "product-import.xlsx";
        return filename.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
