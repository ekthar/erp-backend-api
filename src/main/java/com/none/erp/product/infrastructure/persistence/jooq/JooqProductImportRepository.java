package com.none.erp.product.infrastructure.persistence.jooq;

import com.none.erp.product.domain.repository.ProductImportRepository;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Optional;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Repository
public class JooqProductImportRepository implements ProductImportRepository {
    private final DSLContext dsl;

    public JooqProductImportRepository(DSLContext dsl) {
        this.dsl = dsl;
    }

    @Override
    public Long createPreview(Long organizationId, Long createdBy, String filename, String fileHash,
                              String previewJson, int totalRows, int importableRows, int warningRows,
                              int rejectedRows, OffsetDateTime createdAt) {
        Record record = dsl.insertInto(table("product_import_batches"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("created_by", Long.class), createdBy)
                .set(field("original_filename", String.class), filename)
                .set(field("file_sha256", String.class), fileHash)
                .set(field("status", String.class), "PREVIEWED")
                .set(field("preview_json", String.class), previewJson)
                .set(field("total_rows", Integer.class), totalRows)
                .set(field("importable_rows", Integer.class), importableRows)
                .set(field("warning_rows", Integer.class), warningRows)
                .set(field("rejected_rows", Integer.class), rejectedRows)
                .set(field("committed_rows", Integer.class), 0)
                .set(field("skipped_rows", Integer.class), 0)
                .set(field("created_at", OffsetDateTime.class), createdAt)
                .returning(field("id", Long.class))
                .fetchOne();
        if (record == null) {
            throw new IllegalStateException("Product import preview was not created");
        }
        return record.get(field("id", Long.class));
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
                        record.get(field("status", String.class)),
                        record.get(field("preview_json", String.class)),
                        value(record, "total_rows"),
                        value(record, "importable_rows"),
                        value(record, "warning_rows"),
                        value(record, "rejected_rows"),
                        value(record, "committed_rows"),
                        value(record, "skipped_rows")));
    }

    @Override
    public boolean markCommitted(Long id, Long organizationId, int committedRows, int skippedRows,
                                 OffsetDateTime completedAt) {
        return dsl.update(table("product_import_batches"))
                .set(field("status", String.class), "COMMITTED")
                .set(field("committed_rows", Integer.class), committedRows)
                .set(field("skipped_rows", Integer.class), skippedRows)
                .set(field("completed_at", OffsetDateTime.class), completedAt)
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .and(field("status", String.class).eq("PREVIEWED"))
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

    private int value(Record record, String name) {
        Integer value = record.get(field(name, Integer.class));
        return value == null ? 0 : value;
    }
}
