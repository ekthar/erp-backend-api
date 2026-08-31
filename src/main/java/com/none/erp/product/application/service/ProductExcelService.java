package com.none.erp.product.application.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.category.domain.model.Category;
import com.none.erp.category.domain.repository.CategoryRepository;
import com.none.erp.product.application.dto.ProductDto;
import com.none.erp.product.application.dto.ProductExcelDto;
import com.none.erp.product.domain.exception.ProductAlreadyExistsException;
import com.none.erp.product.domain.exception.ProductExcelImportExceptions;
import com.none.erp.product.domain.model.CategoryResolutionStatus;
import com.none.erp.product.domain.model.ImportBatchStatus;
import com.none.erp.product.domain.model.ImportRowStatus;
import com.none.erp.product.domain.repository.ProductImportRepository;
import com.none.erp.product.domain.repository.ProductRepository;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.dao.DataIntegrityViolationException;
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
import java.time.Duration;
import java.util.UUID;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import com.none.erp.shared.domain.type.ActionType;

@Service
public class ProductExcelService {
    private static final int MAX_ROWS = 5_000;
    private static final List<String> HEADERS = List.of(
            "SKU", "Name", "Description", "Product Type", "Track Batch", "Track Serial", "Track Expiry", "Manual Barcode",
            "Category Code", "Category Name", "Subcategory Code", "Subcategory Name");

    private final ProductRepository productRepository;
    private final BarcodeRepository barcodeRepository;
    private final CategoryRepository categoryRepository;
    private final ProductService productService;
    private final ProductImportRepository importRepository;
    private final AuditLogWriter auditLogWriter;
    private final ObjectMapper objectMapper;
    private final DataFormatter formatter = new DataFormatter(Locale.ROOT);

    public ProductExcelService(ProductRepository productRepository,
                               BarcodeRepository barcodeRepository,
                               CategoryRepository categoryRepository,
                               ProductService productService,
                               ProductImportRepository importRepository,
                               ObjectMapper objectMapper,
                               AuditLogWriter auditLogWriter) {
        this.productRepository = productRepository;
        this.barcodeRepository = barcodeRepository;
        this.categoryRepository = categoryRepository;
        this.productService = productService;
        this.importRepository = importRepository;
        this.objectMapper = objectMapper;
        this.auditLogWriter = auditLogWriter;
    }

    @Transactional
    public ProductExcelDto.PreviewResponse preview(MultipartFile file) {
        Long organizationId = requiredOrganizationId();
        validateUpload(file);
        String hash = sha256(file);
        List<ProductExcelDto.RowResult> rows = parseAndValidate(file, organizationId);
        List<ProductExcelDto.DuplicateGroup> groups = duplicateGroups(rows);
        int importable = importableCount(rows);
        int warnings = warningCount(rows);
        int rejected = rows.size() - importable;
        String commitToken = UUID.randomUUID().toString();
        OffsetDateTime now = OffsetDateTime.now();
        ProductExcelDto.PreviewResponse response = new ProductExcelDto.PreviewResponse(
                null, ImportBatchStatus.PREVIEWED.code(), hash, commitToken, rows.size(), importable, warnings, rejected, rows, groups);
        try {
            Long id = importRepository.createPreview(
                    organizationId,
                    CurrentUserContext.getCurrentUserId().orElse(null),
                    safeFilename(file.getOriginalFilename()),
                    hash,
                    sha256Hex(commitToken),
                    objectMapper.writeValueAsString(response.withoutCommitToken()),
                    rows.size(), importable, warnings, rejected, now, now.plus(Duration.ofMinutes(30)));
            importRepository.saveRows(id, rows.stream().map(this::toImportRow).toList());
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
            return response.withImportBatchId(batch.id()).withPreviewVersion(batch.previewVersion()).withoutCommitToken();
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to read product import preview", exception);
        }
    }

    // Deliberately NOT @Transactional: each approved row is created through
    // createProductInNewTransaction (REQUIRES_NEW), so a PostgreSQL constraint
    // failure aborts only that row's transaction and can never poison a
    // batch-wide one (rollback-only). Rows already created stay committed if a
    // later row fails or the process dies; re-running commit is safe because
    // the conflict precheck skips SKUs/barcodes from earlier attempts.
    public ProductExcelDto.CommitResponse commit(Long id, boolean confirm, String commitToken) {
        if (!confirm) {
            throw new IllegalArgumentException("Import confirmation is required");
        }
        Long organizationId = requiredOrganizationId();
        ProductImportRepository.ImportBatch batch = importRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new ProductExcelImportExceptions.ImportNotFound(id));
        if (ImportBatchStatus.COMMITTED.code().equals(batch.status())) {
            return new ProductExcelDto.CommitResponse(id, batch.status(), batch.committedRows(), batch.skippedRows(),
                    "Import was already committed");
        }
        if (!ImportBatchStatus.PREVIEWED.code().equals(batch.status())) {
            throw new ProductExcelImportExceptions.ImportNotCommitable(id, batch.status());
        }
        if (commitToken == null || !sha256Hex(commitToken).equals(batch.commitToken())) {
            throw new ProductExcelImportExceptions.ImportTokenMismatch();
        }
        if (batch.expiresAt() == null || batch.expiresAt().isBefore(OffsetDateTime.now())) {
            throw new ProductExcelImportExceptions.ImportNotCommitable(id, "EXPIRED");
        }

        ProductExcelDto.PreviewResponse preview = readPreview(batch);
        int committed = 0;
        int skipped = 0;
        OffsetDateTime now = OffsetDateTime.now();
        List<ProductImportRepository.RowOutcome> outcomes = new ArrayList<>();
        for (ProductExcelDto.RowResult row : preview.rows()) {
            if (!row.importable()) {
                skipped++;
                outcomes.add(new ProductImportRepository.RowOutcome(row.rowNumber(), "SKIPPED",
                        "VALIDATION_ERROR", null, now));
                continue;
            }
            String outcomeCode = null;
            Long createdProductId = null;
            // Recheck conflicts at commit time; the unique constraints remain
            // authoritative for races, and a losing insert is skipped below.
            if (productRepository.existsBySku(row.sku())) {
                outcomeCode = "SKU_ALREADY_EXISTS";
            } else if (row.manualBarcode() != null && barcodeRepository.existsByValue(row.manualBarcode())) {
                outcomeCode = "BARCODE_ALREADY_EXISTS";
            } else {
                try {
                    var response = productService.createProductInNewTransaction(new ProductDto.CreateProductRequest(
                            row.sku(), row.name(), row.description(), row.productType(),
                            row.trackBatch(), row.trackSerial(), row.trackExpiry(), row.manualBarcode(),
                            row.classificationCategoryId(), null));
                    createdProductId = response.id();
                } catch (ProductAlreadyExistsException | DataIntegrityViolationException exception) {
                    outcomeCode = "CONCURRENT_CONFLICT";
                }
            }
            if (createdProductId != null) {
                committed++;
            } else {
                skipped++;
            }
            outcomes.add(new ProductImportRepository.RowOutcome(row.rowNumber(),
                    createdProductId != null ? "IMPORTED" : "SKIPPED",
                    outcomeCode, createdProductId, now));
        }
        importRepository.saveOutcomes(id, organizationId, outcomes);
        if (!importRepository.markCommitted(id, organizationId, committed, skipped, OffsetDateTime.now())) {
            throw new ProductExcelImportExceptions.ImportNotCommitable(id, "CONCURRENT_UPDATE");
        }
        return new ProductExcelDto.CommitResponse(id, ImportBatchStatus.COMMITTED.code(), committed, skipped,
                "Valid product rows were imported; existing and invalid rows were left unchanged");
    }

    @Transactional
    public ProductExcelDto.PreviewResponse bulkAssignCategory(Long id, ProductExcelDto.BulkCategoryAssignmentRequest request) {
        Long organizationId = requiredOrganizationId();
        if (request == null || request.rowNumbers() == null || request.rowNumbers().isEmpty()) {
            throw new IllegalArgumentException("At least one import row must be selected");
        }
        if (request.categoryId() == null) {
            throw new IllegalArgumentException("Category is required for bulk assignment");
        }
        Category category = categoryRepository.findByIdAndOrganizationId(request.categoryId(), organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Category does not exist in the current organization"));
        if (!category.isActive()) throw new IllegalArgumentException("Category is inactive");
        Category subcategory = null;
        if (request.subcategoryId() != null) {
            subcategory = categoryRepository.findByIdAndOrganizationId(request.subcategoryId(), organizationId)
                    .orElseThrow(() -> new IllegalArgumentException("Subcategory does not exist in the current organization"));
            if (!subcategory.isActive()) throw new IllegalArgumentException("Subcategory is inactive");
            if (!category.getId().equals(subcategory.getParentId())) {
                throw new IllegalArgumentException("Subcategory does not belong to the selected category");
            }
        }

        ProductImportRepository.ImportBatch batch = importRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new ProductExcelImportExceptions.ImportNotFound(id));
        if (!ImportBatchStatus.PREVIEWED.code().equals(batch.status())) {
            throw new ProductExcelImportExceptions.ImportNotCommitable(id, batch.status());
        }
        if (batch.previewVersion() != request.expectedPreviewVersion()) {
            throw new ProductExcelImportExceptions.ImportNotCommitable(id, "STALE_PREVIEW");
        }
        ProductExcelDto.PreviewResponse current = readPreview(batch);
        List<Integer> selectedRows = request.rowNumbers().stream().distinct().toList();
        Category selectedSubcategory = subcategory;
        List<ProductExcelDto.RowResult> updatedRows = current.rows().stream()
                .map(row -> selectedRows.contains(row.rowNumber())
                        ? withClassification(row, category, selectedSubcategory)
                        : row)
                .toList();
        long selectedCount = updatedRows.stream().filter(row -> selectedRows.contains(row.rowNumber())).count();
        if (selectedCount != selectedRows.size()) {
            throw new IllegalArgumentException("One or more selected rows do not belong to this import preview");
        }
        int importable = importableCount(updatedRows);
        int warnings = warningCount(updatedRows);
        int rejected = updatedRows.size() - importable;
        long nextVersion = batch.previewVersion() + 1;
        ProductExcelDto.PreviewResponse updated = new ProductExcelDto.PreviewResponse(
                id, ImportBatchStatus.PREVIEWED.code(), current.fileHash(), null, current.totalRows(), importable,
                warnings, rejected, updatedRows, duplicateGroups(updatedRows), nextVersion);
        try {
            boolean saved = importRepository.updateCategoryAssignment(
                    id, organizationId, selectedRows, category.getId(), category.getCode(), category.getName(),
                    subcategory == null ? null : subcategory.getId(),
                    subcategory == null ? null : subcategory.getCode(),
                    subcategory == null ? null : subcategory.getName(),
                    request.expectedPreviewVersion(), objectMapper.writeValueAsString(updated),
                    importable, warnings, rejected, nextVersion);
            if (!saved) throw new ProductExcelImportExceptions.ImportNotCommitable(id, "STALE_PREVIEW");
            if (auditLogWriter != null) {
                Map<String, Object> details = new LinkedHashMap<>();
                details.put("rowNumbers", selectedRows);
                details.put("categoryId", category.getId());
                details.put("subcategoryId", subcategory == null ? null : subcategory.getId());
                auditLogWriter.write(organizationId, CurrentUserContext.getCurrentUserId().orElse(null),
                        "PRODUCT_IMPORT_BATCH", id, ActionType.CATEGORY_BULK_ASSIGN.name(), current.fileHash(),
                        objectMapper.writeValueAsString(details));
            }
            return updated;
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to store category assignment preview", exception);
        }
    }

    // TODO(pagination): filtering/sorting runs against the serialized preview held
    //  in memory. Acceptable at the current MAX_ROWS=5_000 ceiling; once imports grow,
    //  product_import_rows should become the query source for true server-side
    //  pagination instead.
    @Transactional(readOnly = true)
    public ProductExcelDto.PreviewResponse queryRows(Long id, ProductExcelDto.PreviewQuery query) {
        ProductExcelDto.PreviewResponse preview = getPreview(id);
        ProductExcelDto.PreviewQuery effective = query == null
                ? new ProductExcelDto.PreviewQuery(0, 100, null, null, null, null, "rowNumber", "asc")
                : query;
        int page = Math.max(0, effective.page());
        int size = effective.size() <= 0 ? 100 : Math.min(effective.size(), 100);
        List<ProductExcelDto.RowResult> filtered = preview.rows().stream()
                .filter(row -> matches(row, effective))
                .sorted(rowComparator(effective.sortBy(), effective.direction()))
                .toList();
        int from = (int) Math.min((long) page * size, filtered.size());
        int to = Math.min(from + size, filtered.size());
        List<ProductExcelDto.RowResult> pageRows = filtered.subList(from, to);
        int importable = importableCount(filtered);
        int warnings = warningCount(filtered);
        return new ProductExcelDto.PreviewResponse(preview.importBatchId(), preview.status(), preview.fileHash(),
                null, filtered.size(), importable, warnings, filtered.size() - importable,
                pageRows, duplicateGroups(filtered), preview.previewVersion());
    }

    private static int importableCount(List<ProductExcelDto.RowResult> rows) {
        return (int) rows.stream().filter(ProductExcelDto.RowResult::importable).count();
    }

    private static int warningCount(List<ProductExcelDto.RowResult> rows) {
        return (int) rows.stream()
                .filter(row -> row.importable() && !row.warnings().isEmpty())
                .count();
    }

    private static String rowStatus(List<ProductExcelDto.RowIssue> errors, List<ProductExcelDto.RowIssue> warnings) {
        if (!errors.isEmpty()) {
            return ImportRowStatus.REJECTED.code();
        }
        return warnings.isEmpty() ? ImportRowStatus.IMPORTABLE.code() : ImportRowStatus.IMPORTABLE_WITH_WARNING.code();
    }

    private ProductExcelDto.RowResult withClassification(ProductExcelDto.RowResult row, Category category, Category subcategory) {
        List<ProductExcelDto.RowIssue> errors = row.errors().stream()
                .filter(issue -> !issue.column().toLowerCase(Locale.ROOT).contains("category"))
                .toList();
        Long classificationId = subcategory == null ? category.getId() : subcategory.getId();
        String status = rowStatus(errors, row.warnings());
        return new ProductExcelDto.RowResult(row.rowNumber(), status, row.sku(), row.name(), row.description(),
                row.productType(), row.trackBatch(), row.trackSerial(), row.trackExpiry(), row.manualBarcode(),
                errors, row.warnings(), classificationId, category.getId(), category.getCode(), category.getName(),
                subcategory == null ? null : subcategory.getId(), subcategory == null ? null : subcategory.getCode(),
                subcategory == null ? null : subcategory.getName(), CategoryResolutionStatus.ASSIGNED.code());
    }

    private boolean matches(ProductExcelDto.RowResult row, ProductExcelDto.PreviewQuery query) {
        return contains(row.status(), query.status())
                && contains(row.sku(), query.sku())
                && contains(row.name(), query.name())
                && contains(row.categoryStatus(), query.categoryStatus());
    }

    private boolean contains(String value, String filter) {
        return filter == null || filter.isBlank() || (value != null && value.toLowerCase(Locale.ROOT).contains(filter.trim().toLowerCase(Locale.ROOT)));
    }

    private Comparator<ProductExcelDto.RowResult> rowComparator(String sortBy, String direction) {
        Comparator<ProductExcelDto.RowResult> comparator = switch (sortBy == null ? "rowNumber" : sortBy) {
            case "sku" -> Comparator.comparing(ProductExcelDto.RowResult::sku, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "name" -> Comparator.comparing(ProductExcelDto.RowResult::name, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "status" -> Comparator.comparing(ProductExcelDto.RowResult::status, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "categoryStatus" -> Comparator.comparing(ProductExcelDto.RowResult::categoryStatus, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "categoryName" -> Comparator.comparing(ProductExcelDto.RowResult::categoryName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            case "subcategoryName" -> Comparator.comparing(ProductExcelDto.RowResult::subcategoryName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER));
            default -> Comparator.comparingInt(ProductExcelDto.RowResult::rowNumber);
        };
        return "desc".equalsIgnoreCase(direction) ? comparator.reversed() : comparator;
    }

    @Transactional(readOnly = true)
    public byte[] errorWorkbook(Long id) {
        ProductExcelDto.PreviewResponse preview = getPreview(id);
        try (Workbook workbook = new org.apache.poi.xssf.usermodel.XSSFWorkbook();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Validation Results");
            String[] headers = {"Row", "Status", "SKU", "Name", "Product Type", "Manual Barcode", "Category", "Subcategory", "Category Status", "Errors", "Warnings"};
            Row header = sheet.createRow(0);
            for (int i = 0; i < headers.length; i++) header.createCell(i, CellType.STRING).setCellValue(headers[i]);
            int outputRow = 1;
            for (ProductExcelDto.RowResult row : preview.rows()) {
                if (row.errors().isEmpty() && row.warnings().isEmpty()) continue;
                Row result = sheet.createRow(outputRow++);
                text(result.createCell(0), row.rowNumber());
                text(result.createCell(1), row.status());
                text(result.createCell(2), row.sku());
                text(result.createCell(3), row.name());
                text(result.createCell(4), row.productType());
                text(result.createCell(5), row.manualBarcode());
                text(result.createCell(6), row.categoryName());
                text(result.createCell(7), row.subcategoryName());
                text(result.createCell(8), row.categoryStatus());
                text(result.createCell(9), row.errors().stream().map(ProductExcelDto.RowIssue::message).collect(Collectors.joining(" | ")));
                text(result.createCell(10), row.warnings().stream().map(ProductExcelDto.RowIssue::message).collect(Collectors.joining(" | ")));
            }
            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(outputRow - 1, 1), 0, headers.length - 1));
            workbook.write(output);
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to generate product import validation workbook", exception);
        }
    }

    private void text(Cell cell, Object value) {
        cell.setCellValue(value == null ? "" : String.valueOf(value));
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
                    {"Manual Barcode", "Optional; must be unique; AUTO barcode is always generated"},
                    {"Category Code / Name", "Optional; resolve against active categories in the current organization"},
                    {"Subcategory Code / Name", "Optional; must be an active child of the selected category"}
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
            Map<String, Integer> columns = validateHeaders(sheet.getRow(0));
            List<ParsedRow> parsed = new ArrayList<>();
            int nonEmptyRows = 0;
            for (int i = 1; i <= sheet.getLastRowNum(); i++) {
                Row row = sheet.getRow(i);
                if (isEmpty(row, columns)) {
                    continue;
                }
                nonEmptyRows++;
                if (nonEmptyRows > MAX_ROWS) {
                    throw new ProductExcelImportExceptions.InvalidWorkbook("Workbook exceeds the maximum of " + MAX_ROWS + " product rows");
                }
                parsed.add(parseRow(row, columns));
            }
            return finalizeRows(parsed, organizationId);
        } catch (ProductExcelImportExceptions.InvalidWorkbook exception) {
            throw exception;
        } catch (Exception exception) {
            throw new ProductExcelImportExceptions.InvalidWorkbook("Unable to read a valid .xlsx workbook");
        }
    }

    private ParsedRow parseRow(Row row, Map<String, Integer> columns) {
        int rowNumber = row.getRowNum() + 1;
        List<ProductExcelDto.RowIssue> errors = new ArrayList<>();
        String sku = text(cell(row, columns, "SKU"), rowNumber, "SKU", errors);
        String name = text(cell(row, columns, "Name"), rowNumber, "Name", errors);
        String description = nullableText(cell(row, columns, "Description"), rowNumber, "Description", errors);
        String productType = text(cell(row, columns, "Product Type"), rowNumber, "Product Type", errors);
        Boolean trackBatch = bool(cell(row, columns, "Track Batch"), rowNumber, "Track Batch", errors);
        Boolean trackSerial = bool(cell(row, columns, "Track Serial"), rowNumber, "Track Serial", errors);
        Boolean trackExpiry = bool(cell(row, columns, "Track Expiry"), rowNumber, "Track Expiry", errors);
        String manualBarcode = nullableText(cell(row, columns, "Manual Barcode"), rowNumber, "Manual Barcode", errors);
        String categoryCode = nullableText(cell(row, columns, "Category Code"), rowNumber, "Category Code", errors);
        String categoryName = nullableText(cell(row, columns, "Category Name"), rowNumber, "Category Name", errors);
        String subcategoryCode = nullableText(cell(row, columns, "Subcategory Code"), rowNumber, "Subcategory Code", errors);
        String subcategoryName = nullableText(cell(row, columns, "Subcategory Name"), rowNumber, "Subcategory Name", errors);

        length(sku, 50, rowNumber, "SKU", errors);
        length(name, 200, rowNumber, "Name", errors);
        length(description, 5000, rowNumber, "Description", errors);
        length(productType, 30, rowNumber, "Product Type", errors);
        length(manualBarcode, 100, rowNumber, "Manual Barcode", errors);
        length(categoryCode, 40, rowNumber, "Category Code", errors);
        length(categoryName, 120, rowNumber, "Category Name", errors);
        length(subcategoryCode, 40, rowNumber, "Subcategory Code", errors);
        length(subcategoryName, 120, rowNumber, "Subcategory Name", errors);
        if (productType != null) {
            productType = productType.toUpperCase(Locale.ROOT);
        }
        return new ParsedRow(rowNumber, sku, name, description, productType, trackBatch, trackSerial, trackExpiry,
                manualBarcode, categoryCode, categoryName, subcategoryCode, subcategoryName,
                List.copyOf(errors), List.of());
    }

    private List<ProductExcelDto.RowResult> finalizeRows(List<ParsedRow> parsed, Long organizationId) {
        Set<String> existingSkus = Set.copyOf(productRepository.findExistingSkuValues(
                parsed.stream().map(ParsedRow::sku).filter(Objects::nonNull).toList()));
        Set<String> existingBarcodes = Set.copyOf(barcodeRepository.findExistingValues(
                parsed.stream().map(ParsedRow::manualBarcode).filter(Objects::nonNull).toList()));
        Set<String> existingNames = Set.copyOf(productRepository.findExistingNameValues(organizationId,
                parsed.stream().map(ParsedRow::name).filter(Objects::nonNull).toList()));
        boolean needsCategories = parsed.stream().anyMatch(row ->
                row.categoryCode() != null || row.categoryName() != null
                        || row.subcategoryCode() != null || row.subcategoryName() != null);
        CategoryIndex categories = needsCategories
                ? loadCategoryIndex(organizationId)
                : new CategoryIndex(Map.of(), Map.of());

        List<ProductExcelDto.RowResult> rows = new ArrayList<>(parsed.size());
        for (ParsedRow parsedRow : parsed) {
            List<ProductExcelDto.RowIssue> errors = new ArrayList<>(parsedRow.errors());
            List<ProductExcelDto.RowIssue> warnings = new ArrayList<>(parsedRow.warnings());
            ClassificationResult classification = resolveClassification(categories, parsedRow.rowNumber(),
                    parsedRow.categoryCode(), parsedRow.categoryName(), parsedRow.subcategoryCode(),
                    parsedRow.subcategoryName(), errors, warnings);
            if (parsedRow.sku() != null && existingSkus.contains(parsedRow.sku().toLowerCase(Locale.ROOT))) {
                errors.add(issue(parsedRow.rowNumber(), "SKU", "SKU_ALREADY_EXISTS",
                        "SKU already exists; existing product will not be changed"));
            }
            if (parsedRow.manualBarcode() != null && existingBarcodes.contains(parsedRow.manualBarcode().toLowerCase(Locale.ROOT))) {
                errors.add(issue(parsedRow.rowNumber(), "Manual Barcode", "BARCODE_ALREADY_EXISTS",
                        "Manual barcode already belongs to a product"));
            }
            if (parsedRow.name() != null && existingNames.contains(parsedRow.name().toLowerCase(Locale.ROOT))) {
                warnings.add(issue(parsedRow.rowNumber(), "Name", "POSSIBLE_DUPLICATE_NAME",
                        "A product with the same name already exists"));
            }
            String status = rowStatus(errors, warnings);
            rows.add(new ProductExcelDto.RowResult(parsedRow.rowNumber(), status, parsedRow.sku(), parsedRow.name(),
                    parsedRow.description(), parsedRow.productType(), parsedRow.trackBatch(), parsedRow.trackSerial(),
                    parsedRow.trackExpiry(), parsedRow.manualBarcode(), List.copyOf(errors), List.copyOf(warnings),
                    classification.classificationCategoryId(), classification.categoryId(), classification.categoryCode(),
                    classification.categoryName(), classification.subcategoryId(), classification.subcategoryCode(),
                    classification.subcategoryName(), classification.status()));
        }
        return applyDuplicateRules(rows);
    }

    private CategoryIndex loadCategoryIndex(Long organizationId) {
        Map<String, Category> byCode = new HashMap<>();
        Map<String, List<Category>> byName = new HashMap<>();
        for (Category category : categoryRepository.findAllForLookup(organizationId)) {
            if (category.getCode() != null) {
                byCode.putIfAbsent(category.getCode().toLowerCase(Locale.ROOT), category);
            }
            if (category.getName() != null) {
                byName.computeIfAbsent(category.getName().toLowerCase(Locale.ROOT), key -> new ArrayList<>()).add(category);
            }
        }
        return new CategoryIndex(byCode, byName);
    }

    private record ParsedRow(int rowNumber, String sku, String name, String description, String productType,
                             Boolean trackBatch, Boolean trackSerial, Boolean trackExpiry,
                             String manualBarcode, String categoryCode, String categoryName,
                             String subcategoryCode, String subcategoryName,
                             List<ProductExcelDto.RowIssue> errors, List<ProductExcelDto.RowIssue> warnings) {
    }

    private record CategoryIndex(Map<String, Category> byCode, Map<String, List<Category>> byName) {
    }

    private ClassificationResult resolveClassification(CategoryIndex categories, int rowNumber,
                                                       String categoryCode, String categoryName,
                                                       String subcategoryCode, String subcategoryName,
                                                       List<ProductExcelDto.RowIssue> errors,
                                                       List<ProductExcelDto.RowIssue> warnings) {
        if (categoryCode == null && categoryName == null && subcategoryCode == null && subcategoryName == null) {
            return new ClassificationResult(null, null, null, null, null, null, null, CategoryResolutionStatus.MISSING.code());
        }
        if (categoryCode == null && categoryName == null) {
            errors.add(issue(rowNumber, "Category", "CATEGORY_REQUIRED", "Category is required when a subcategory is supplied"));
            return new ClassificationResult(null, null, null, null, null, subcategoryCode, subcategoryName, CategoryResolutionStatus.NOT_FOUND.code());
        }
        if (categoryCode == null && nameMatchesMultiple(categories, categoryName)) {
            errors.add(issue(rowNumber, "Category", "CATEGORY_AMBIGUOUS", "Category name matches multiple categories; provide a category code or select one in preview"));
            return new ClassificationResult(null, null, null, categoryName, null, subcategoryCode, subcategoryName, CategoryResolutionStatus.AMBIGUOUS.code());
        }
        Category category = resolveCategory(categories, categoryCode, categoryName);
        if (category == null) {
            errors.add(issue(rowNumber, "Category", "CATEGORY_NOT_FOUND", "Category could not be resolved in the current organization"));
            return new ClassificationResult(null, null, categoryCode, categoryName, null, subcategoryCode, subcategoryName, CategoryResolutionStatus.NOT_FOUND.code());
        }
        if (!category.isActive()) {
            errors.add(issue(rowNumber, "Category", "CATEGORY_INACTIVE", "Category is inactive"));
            return new ClassificationResult(null, category.getId(), category.getCode(), category.getName(), null,
                    subcategoryCode, subcategoryName, CategoryResolutionStatus.INACTIVE.code());
        }
        if (subcategoryCode == null && subcategoryName == null) {
            return new ClassificationResult(category.getId(), category.getId(), category.getCode(), category.getName(),
                    null, null, null, CategoryResolutionStatus.ASSIGNED.code());
        }
        if (subcategoryCode == null && nameMatchesMultiple(categories, subcategoryName)) {
            errors.add(issue(rowNumber, "Subcategory", "SUBCATEGORY_AMBIGUOUS", "Subcategory name matches multiple categories; provide a subcategory code or select one in preview"));
            return new ClassificationResult(null, category.getId(), category.getCode(), category.getName(), null,
                    null, subcategoryName, CategoryResolutionStatus.AMBIGUOUS.code());
        }
        Category subcategory = resolveCategory(categories, subcategoryCode, subcategoryName);
        if (subcategory == null) {
            errors.add(issue(rowNumber, "Subcategory", "SUBCATEGORY_NOT_FOUND", "Subcategory could not be resolved in the current organization"));
            return new ClassificationResult(null, category.getId(), category.getCode(), category.getName(), null,
                    subcategoryCode, subcategoryName, CategoryResolutionStatus.NOT_FOUND.code());
        }
        if (!subcategory.isActive()) {
            errors.add(issue(rowNumber, "Subcategory", "SUBCATEGORY_INACTIVE", "Subcategory is inactive"));
            return new ClassificationResult(null, category.getId(), category.getCode(), category.getName(), subcategory.getId(),
                    subcategory.getCode(), subcategory.getName(), CategoryResolutionStatus.INACTIVE.code());
        }
        if (!category.getId().equals(subcategory.getParentId())) {
            errors.add(issue(rowNumber, "Subcategory", "SUBCATEGORY_NOT_CHILD", "Subcategory does not belong to the selected category"));
            return new ClassificationResult(null, category.getId(), category.getCode(), category.getName(), subcategory.getId(),
                    subcategory.getCode(), subcategory.getName(), CategoryResolutionStatus.INVALID_PARENT.code());
        }
        return new ClassificationResult(subcategory.getId(), category.getId(), category.getCode(), category.getName(),
                subcategory.getId(), subcategory.getCode(), subcategory.getName(), CategoryResolutionStatus.ASSIGNED.code());
    }

    private boolean nameMatchesMultiple(CategoryIndex categories, String name) {
        return name != null && categories.byName().getOrDefault(name.toLowerCase(Locale.ROOT), List.of()).size() > 1;
    }

    private Category resolveCategory(CategoryIndex categories, String code, String name) {
        if (code != null) {
            return categories.byCode().get(code.toLowerCase(Locale.ROOT));
        }
        List<Category> matches = categories.byName()
                .getOrDefault(name == null ? "" : name.toLowerCase(Locale.ROOT), List.of());
        return matches.size() == 1 ? matches.get(0) : null;
    }

    private record ClassificationResult(Long classificationCategoryId, Long categoryId, String categoryCode,
                                        String categoryName, Long subcategoryId, String subcategoryCode,
                                        String subcategoryName, String status) {
    }

    private ProductImportRepository.ImportRow toImportRow(ProductExcelDto.RowResult row) {
        try {
            return new ProductImportRepository.ImportRow(
                    row.rowNumber(), row.status(), row.sku(), row.name(), row.description(), row.productType(),
                    Boolean.TRUE.equals(row.trackBatch()), Boolean.TRUE.equals(row.trackSerial()),
                    Boolean.TRUE.equals(row.trackExpiry()), row.manualBarcode(), row.classificationCategoryId(), row.categoryId(),
                    row.categoryCode(), row.categoryName(), row.subcategoryId(), row.subcategoryCode(), row.subcategoryName(),
                    row.categoryStatus(), objectMapper.writeValueAsString(row.errors()), objectMapper.writeValueAsString(row.warnings()));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialize product import issues", exception);
        }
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
            String status = rowStatus(errors, row.warnings());
            changed.add(new ProductExcelDto.RowResult(row.rowNumber(), status, row.sku(), row.name(), row.description(),
                    row.productType(), row.trackBatch(), row.trackSerial(), row.trackExpiry(), row.manualBarcode(),
                    List.copyOf(errors), row.warnings(), row.classificationCategoryId(), row.categoryId(), row.categoryCode(),
                    row.categoryName(), row.subcategoryId(), row.subcategoryCode(), row.subcategoryName(), row.categoryStatus()));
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

    private Map<String, Integer> validateHeaders(Row header) {
        if (header == null || header.getLastCellNum() <= 0) {
            throw new ProductExcelImportExceptions.InvalidWorkbook("The workbook is missing product headers");
        }
        Map<String, Integer> columns = new LinkedHashMap<>();
        for (int i = 0; i < header.getLastCellNum(); i++) {
            String actual = formatter.formatCellValue(header.getCell(i)).trim();
            String canonical = canonicalHeader(actual);
            if (canonical == null) continue;
            if (columns.put(canonical, i) != null) {
                throw new ProductExcelImportExceptions.InvalidWorkbook("Duplicate product header: " + actual);
            }
        }
        for (String required : List.of("SKU", "Name", "Product Type")) {
            if (!columns.containsKey(required)) {
                throw new ProductExcelImportExceptions.InvalidWorkbook("Missing required product header: " + required);
            }
        }
        return columns;
    }

    private String canonicalHeader(String actual) {
        String normalized = actual.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        return switch (normalized) {
            case "sku", "productcode", "itemcode", "itemcodesku" -> "SKU";
            case "name", "productname", "itemname" -> "Name";
            case "description", "details" -> "Description";
            case "producttype", "type", "itemtype" -> "Product Type";
            case "trackbatch" -> "Track Batch";
            case "trackserial" -> "Track Serial";
            case "trackexpiry", "trackexpiration" -> "Track Expiry";
            case "manualbarcode", "barcode", "barcodevalue", "barcodenumber" -> "Manual Barcode";
            case "categorycode", "categoryid" -> "Category Code";
            case "categoryname", "category" -> "Category Name";
            case "subcategorycode", "subcategoryid" -> "Subcategory Code";
            case "subcategoryname", "subcategory" -> "Subcategory Name";
            default -> null;
        };
    }

    private Cell cell(Row row, Map<String, Integer> columns, String header) {
        Integer index = columns.get(header);
        return index == null ? null : row.getCell(index);
    }

    private boolean isEmpty(Row row, Map<String, Integer> columns) {
        if (row == null) return true;
        for (Integer index : columns.values()) {
            Cell cell = row.getCell(index);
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

    static String sha256Hex(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder();
            for (byte b : digest) result.append(String.format("%02x", b));
            return result.toString();
        } catch (NoSuchAlgorithmException exception) {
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
