package com.none.erp.product.infrastructure.persistence.jooq;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.product.domain.model.CategoryResolutionStatus;
import com.none.erp.product.domain.model.ImportBatchStatus;
import com.none.erp.product.domain.model.ImportRowStatus;
import com.none.erp.product.domain.repository.ProductImportRepository;
import org.jooq.Condition;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.Record;
import org.jooq.SortOrder;
import org.jooq.Table;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.jooq.impl.DSL.arrayAgg;
import static org.jooq.impl.DSL.count;
import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.lower;
import static org.jooq.impl.DSL.noCondition;
import static org.jooq.impl.DSL.select;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqProductImportRepository implements ProductImportRepository {
    private final DSLContext dsl;
    private final ObjectMapper objectMapper;

    public JooqProductImportRepository(DSLContext dsl, ObjectMapper objectMapper) {
        this.dsl = dsl;
        this.objectMapper = objectMapper;
    }

    @Override
    public Long createPreview(Long organizationId, Long createdBy, String filename, String fileHash, String commitToken,
                              String previewJson, int totalRows, int importableRows, int warningRows,
                              int rejectedRows, OffsetDateTime createdAt, OffsetDateTime expiresAt) {
        Record record = dsl.insertInto(table("product_import_batches"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("created_by", Long.class), createdBy)
                .set(field("original_filename", String.class), filename)
                .set(field("file_sha256", String.class), fileHash)
                .set(field("commit_token", String.class), commitToken)
                .set(field("status", String.class), ImportBatchStatus.PREVIEWED.code())
                .set(field("preview_json", String.class), previewJson)
                .set(field("total_rows", Integer.class), totalRows)
                .set(field("importable_rows", Integer.class), importableRows)
                .set(field("warning_rows", Integer.class), warningRows)
                .set(field("rejected_rows", Integer.class), rejectedRows)
                .set(field("committed_rows", Integer.class), 0)
                .set(field("skipped_rows", Integer.class), 0)
                .set(field("created_at", OffsetDateTime.class), createdAt)
                .set(field("expires_at", OffsetDateTime.class), expiresAt)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Product import preview was not created");
        }
        return record.get(field("id", Long.class));
    }

    @Override
    public void saveRows(Long importBatchId, java.util.List<ImportRow> rows) {
        for (ImportRow row : rows) {
            Record inserted = dsl.insertInto(table("product_import_rows"))
                    .set(field("import_batch_id", Long.class), importBatchId)
                    .set(field("row_number", Integer.class), row.rowNumber())
                    .set(field("status", String.class), row.status())
                    .set(field("sku", String.class), row.sku())
                    .set(field("name", String.class), row.name())
                    .set(field("description", String.class), row.description())
                    .set(field("product_type", String.class), row.productType())
                    .set(field("track_batch", Boolean.class), row.trackBatch())
                    .set(field("track_serial", Boolean.class), row.trackSerial())
                    .set(field("track_expiry", Boolean.class), row.trackExpiry())
                    .set(field("manual_barcode", String.class), row.manualBarcode())
                    .set(field("classification_category_id", Long.class), row.classificationCategoryId())
                    .set(field("category_id", Long.class), row.categoryId())
                    .set(field("category_code", String.class), row.categoryCode())
                    .set(field("category_name", String.class), row.categoryName())
                    .set(field("subcategory_id", Long.class), row.subcategoryId())
                    .set(field("subcategory_code", String.class), row.subcategoryCode())
                    .set(field("subcategory_name", String.class), row.subcategoryName())
                    .set(field("category_status", String.class), row.categoryStatus())
                    .returning(field("id", Long.class))
                    .fetchOne();
            if (inserted == null) {
                throw new IllegalStateException("Product import row was not created");
            }
            Long rowId = inserted.get(field("id", Long.class));
            insertIssues(rowId, "ERROR", row.errorsJson());
            insertIssues(rowId, "WARNING", row.warningsJson());
        }
    }

    private void insertIssues(Long rowId, String severity, String json) {
        if (json == null || json.equals("[]")) return;
        try {
            JsonNode issues = objectMapper.readTree(json);
            for (JsonNode issue : issues) {
                dsl.insertInto(table("product_import_issues"))
                        .set(field("import_row_id", Long.class), rowId)
                        .set(field("severity", String.class), severity)
                        .set(field("column_name", String.class), issue.path("column").asText(null))
                        .set(field("code", String.class), issue.path("code").asText())
                        .set(field("message", String.class), issue.path("message").asText())
                        .execute();
            }
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to persist product import issues", exception);
        }
    }

    @Override
    public Optional<ImportBatch> findByIdAndOrganizationId(Long id, Long organizationId) {
        return dsl.selectFrom(table("product_import_batches"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOptional()
                .map(record -> new ImportBatch(
                        record.get(field("id", Long.class)),
                        record.get(field("organization_id", Long.class)),
                        record.get(field("original_filename", String.class)),
                        record.get(field("file_sha256", String.class)),
                        record.get(field("commit_token", String.class)),
                        record.get(field("status", String.class)),
                        record.get(field("preview_json", String.class)),
                        value(record, "total_rows"),
                        value(record, "importable_rows"),
                        value(record, "warning_rows"),
                        value(record, "rejected_rows"),
                        value(record, "committed_rows"),
                        value(record, "skipped_rows"),
                        record.get(field("expires_at", OffsetDateTime.class)),
                        valueLong(record, "preview_version")));
    }

    @Override
    public boolean markCommitted(Long id, Long organizationId, int committedRows, int skippedRows,
                                 OffsetDateTime completedAt) {
        return dsl.update(table("product_import_batches"))
                .set(field("status", String.class), ImportBatchStatus.COMMITTED.code())
                .set(field("committed_rows", Integer.class), committedRows)
                .set(field("skipped_rows", Integer.class), skippedRows)
                .set(field("completed_at", OffsetDateTime.class), completedAt)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq(ImportBatchStatus.PREVIEWED.code()))
                .execute() == 1;
    }

    @Override
    public boolean updateCategoryAssignment(Long id, Long organizationId, java.util.List<Integer> rowNumbers,
                                            Long categoryId, String categoryCode, String categoryName,
                                            Long subcategoryId, String subcategoryCode, String subcategoryName,
                                            long expectedPreviewVersion, String previewJson,
                                            int importableRows, int warningRows, int rejectedRows,
                                            long newPreviewVersion) {
        if (rowNumbers == null || rowNumbers.isEmpty()) return false;
        int updatedRows = dsl.update(table("product_import_rows"))
                .set(field("category_id", Long.class), categoryId)
                .set(field("category_code", String.class), categoryCode)
                .set(field("category_name", String.class), categoryName)
                .set(field("subcategory_id", Long.class), subcategoryId)
                .set(field("subcategory_code", String.class), subcategoryCode)
                .set(field("subcategory_name", String.class), subcategoryName)
                .set(field("classification_category_id", Long.class), subcategoryId != null ? subcategoryId : categoryId)
                .set(field("category_status", String.class), subcategoryId != null
                        ? CategoryResolutionStatus.ASSIGNED.code()
                        : (categoryId != null ? CategoryResolutionStatus.ASSIGNED.code() : CategoryResolutionStatus.MISSING.code()))
                .where(field("import_batch_id", Long.class).eq(id))
                .and(field("row_number", Integer.class).in(rowNumbers))
                .execute();
        if (updatedRows != rowNumbers.size()) return false;
        return dsl.update(table("product_import_batches"))
                .set(field("preview_json", String.class), previewJson)
                .set(field("importable_rows", Integer.class), importableRows)
                .set(field("warning_rows", Integer.class), warningRows)
                .set(field("rejected_rows", Integer.class), rejectedRows)
                .set(field("preview_version", Long.class), newPreviewVersion)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq(ImportBatchStatus.PREVIEWED.code()))
                .and(field("preview_version", Long.class).eq(expectedPreviewVersion))
                .execute() == 1;
    }

    @Override
    public boolean markFailed(Long id, Long organizationId, String status, OffsetDateTime completedAt) {
        return dsl.update(table("product_import_batches"))
                .set(field("status", String.class), status)
                .set(field("completed_at", OffsetDateTime.class), completedAt)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .execute() == 1;
    }

    @Override
    public void saveOutcomes(Long importBatchId, Long organizationId, java.util.List<RowOutcome> outcomes) {
        if (outcomes == null || outcomes.isEmpty()) return;
        for (RowOutcome outcome : outcomes) {
            dsl.update(table("product_import_rows"))
                    .set(field("outcome_status", String.class), outcome.outcomeStatus())
                    .set(field("outcome_code", String.class), outcome.outcomeCode())
                    .set(field("created_product_id", Long.class), outcome.createdProductId())
                    .set(field("outcome_at", OffsetDateTime.class), outcome.outcomeAt())
                    .where(field("import_batch_id", Long.class).eq(importBatchId))
                    .and(field("row_number", Integer.class).eq(outcome.rowNumber()))
                    .and(field("import_batch_id", Long.class).in(
                            select(field("id", Long.class)).from(table("product_import_batches"))
                                    .where(field("id", Long.class).eq(importBatchId))
                                    .and(field("organization_id", Long.class).eq(organizationId))))
                    .execute();
        }
    }

    @Override
    public RowPage queryRows(Long importBatchId, Long organizationId, String status, String sku, String name,
                             String categoryStatus, String sortBy, boolean descending, long offset, int limit) {
        Table<Record> rows = table("product_import_rows").as("r");
        Table<Record> batches = table("product_import_batches").as("b");
        Field<Long> rowBatchId = field("r.import_batch_id", Long.class);
        Field<Long> rowPk = field("r.id", Long.class);

        Condition where = rowBatchId.eq(importBatchId)
                .and(field("b.organization_id", Long.class).eq(organizationId))
                .and(containsCondition(field("r.status", String.class), status))
                .and(containsCondition(field("r.sku", String.class), sku))
                .and(containsCondition(field("r.name", String.class), name))
                .and(containsCondition(field("r.category_status", String.class), categoryStatus));

        Field<Integer> totalCount = count();
        Field<Integer> importableCount = count().filterWhere(field("r.status", String.class)
                .in(ImportRowStatus.IMPORTABLE.code(), ImportRowStatus.IMPORTABLE_WITH_WARNING.code()));
        Field<Integer> warningCount = count().filterWhere(field("r.status", String.class)
                .eq(ImportRowStatus.IMPORTABLE_WITH_WARNING.code()));

        Record counters = dsl.select(totalCount, importableCount, warningCount)
                .from(rows)
                .join(batches).on(rowBatchId.eq(field("b.id", Long.class)))
                .where(where)
                .fetchOne();
        if (counters == null) {
            return new RowPage(List.of(), 0L, 0L, 0L, List.of());
        }

        var pageRecords = dsl.select(rowPk,
                        field("r.row_number", Integer.class),
                        field("r.status", String.class),
                        field("r.sku", String.class),
                        field("r.name", String.class),
                        field("r.description", String.class),
                        field("r.product_type", String.class),
                        field("r.track_batch", Boolean.class),
                        field("r.track_serial", Boolean.class),
                        field("r.track_expiry", Boolean.class),
                        field("r.manual_barcode", String.class),
                        field("r.classification_category_id", Long.class),
                        field("r.category_id", Long.class),
                        field("r.category_code", String.class),
                        field("r.category_name", String.class),
                        field("r.subcategory_id", Long.class),
                        field("r.subcategory_code", String.class),
                        field("r.subcategory_name", String.class),
                        field("r.category_status", String.class))
                .from(rows)
                .join(batches).on(rowBatchId.eq(field("b.id", Long.class)))
                .where(where)
                .orderBy(sortField(sortBy).sort(descending ? SortOrder.DESC : SortOrder.ASC),
                        field("r.row_number", Integer.class).asc())
                .offset((int) Math.min(offset, Integer.MAX_VALUE))
                .limit(limit)
                .fetch();

        List<Long> rowIds = pageRecords.stream().map(record -> record.get(rowPk)).toList();
        Map<Long, List<RowIssue>> errors = issuesByRow(rowIds, "ERROR");
        Map<Long, List<RowIssue>> warnings = issuesByRow(rowIds, "WARNING");
        List<QueryRow> pageRows = pageRecords.stream()
                .map(record -> mapQueryRow(record, rowPk, errors, warnings))
                .toList();

        List<DuplicateGroup> groups = new java.util.ArrayList<>();
        groups.addAll(duplicateGroups(rows, batches, rowBatchId, where, field("r.sku", String.class), "DUPLICATE_SKU"));
        groups.addAll(duplicateGroups(rows, batches, rowBatchId, where, field("r.manual_barcode", String.class), "DUPLICATE_BARCODE"));
        groups.addAll(duplicateGroups(rows, batches, rowBatchId, where, field("r.name", String.class), "POSSIBLE_DUPLICATE_NAME"));

        return new RowPage(pageRows, counters.get(totalCount), counters.get(importableCount),
                counters.get(warningCount), groups);
    }

    /** Case-insensitive "contains" predicate matching the previous in-memory filter semantics. */
    private Condition containsCondition(Field<String> column, String filter) {
        if (filter == null || filter.isBlank()) return noCondition();
        String escaped = filter.trim().toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return lower(column).like("%" + escaped + "%");
    }

    private Field<?> sortField(String sortBy) {
        return switch (sortBy == null ? "rowNumber" : sortBy) {
            case "sku" -> field("r.sku", String.class);
            case "name" -> field("r.name", String.class);
            case "status" -> field("r.status", String.class);
            case "categoryStatus" -> field("r.category_status", String.class);
            case "categoryName" -> field("r.category_name", String.class);
            case "subcategoryName" -> field("r.subcategory_name", String.class);
            default -> field("r.row_number", Integer.class);
        };
    }

    private QueryRow mapQueryRow(Record record, Field<Long> rowPk,
                                 Map<Long, List<RowIssue>> errors, Map<Long, List<RowIssue>> warnings) {
        Long pk = record.get(rowPk);
        return new QueryRow(
                record.get(field("r.row_number", Integer.class)),
                record.get(field("r.status", String.class)),
                record.get(field("r.sku", String.class)),
                record.get(field("r.name", String.class)),
                record.get(field("r.description", String.class)),
                record.get(field("r.product_type", String.class)),
                Boolean.TRUE.equals(record.get(field("r.track_batch", Boolean.class))),
                Boolean.TRUE.equals(record.get(field("r.track_serial", Boolean.class))),
                Boolean.TRUE.equals(record.get(field("r.track_expiry", Boolean.class))),
                record.get(field("r.manual_barcode", String.class)),
                record.get(field("r.classification_category_id", Long.class)),
                record.get(field("r.category_id", Long.class)),
                record.get(field("r.category_code", String.class)),
                record.get(field("r.category_name", String.class)),
                record.get(field("r.subcategory_id", Long.class)),
                record.get(field("r.subcategory_code", String.class)),
                record.get(field("r.subcategory_name", String.class)),
                record.get(field("r.category_status", String.class)),
                errors.getOrDefault(pk, List.of()),
                warnings.getOrDefault(pk, List.of()));
    }

    private Map<Long, List<RowIssue>> issuesByRow(List<Long> rowIds, String severity) {
        if (rowIds.isEmpty()) return Map.of();
        Field<Long> importRowId = field("i.import_row_id", Long.class);
        Field<Integer> rowNumber = field("r.row_number", Integer.class);
        Field<String> column = field("i.column_name", String.class);
        Field<String> code = field("i.code", String.class);
        Field<String> message = field("i.message", String.class);
        return dsl.select(importRowId, rowNumber, column, code, message)
                .from(table("product_import_issues").as("i"))
                .join(table("product_import_rows").as("r"))
                .on(importRowId.eq(field("r.id", Long.class)))
                .where(importRowId.in(rowIds).and(field("i.severity", String.class).eq(severity)))
                .orderBy(importRowId.asc(), field("i.id", Long.class).asc())
                .fetch(record -> Map.entry(record.get(importRowId), new RowIssue(
                        record.get(rowNumber), record.get(column), record.get(code), record.get(message))))
                .stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey,
                        Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
    }

    /** Finds duplicated normalized values in SQL; mirrors the previous in-memory duplicateGroups logic. */
    private List<DuplicateGroup> duplicateGroups(Table<Record> rows, Table<Record> batches, Field<Long> rowBatchId,
                                                 Condition where, Field<String> valueColumn, String type) {
        Field<String> normalized = lower(valueColumn);
        Field<Integer[]> rowNumbers = arrayAgg(field("r.row_number", Integer.class))
                .orderBy(field("r.row_number", Integer.class).asc());
        return dsl.select(normalized, rowNumbers)
                .from(rows)
                .join(batches).on(rowBatchId.eq(field("b.id", Long.class)))
                .where(where.and(valueColumn.isNotNull()))
                .groupBy(normalized)
                .having(count().gt(1))
                .fetch(record -> new DuplicateGroup(type, record.get(normalized), List.of(record.get(rowNumbers))));
    }

    private long valueLong(Record record, String name) {
        Long value = record.get(field(name, Long.class));
        return value == null ? 0L : value;
    }

    private int value(Record record, String name) {
        Integer value = record.get(field(name, Integer.class));
        return value == null ? 0 : value;
    }
}
