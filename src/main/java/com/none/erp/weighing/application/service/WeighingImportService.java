package com.none.erp.weighing.application.service;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.weighing.application.dto.WeighingDto;
import com.none.erp.weighing.application.dto.WeighingDto.ImportResponse;
import com.none.erp.weighing.application.dto.WeighingDto.ImportRowError;
import com.none.erp.weighing.application.dto.WeighingDto.WeighingRecordResponse;
import org.jooq.DSLContext;
import org.jooq.Record;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

import static org.jooq.impl.DSL.field;
import static org.jooq.impl.DSL.table;

@Service
public class WeighingImportService {

    private final DSLContext dsl;
    private final WeighingCsvParser parser;
    private final AuditLogWriter auditLogWriter;

    public WeighingImportService(DSLContext dsl, WeighingCsvParser parser, AuditLogWriter auditLogWriter) {
        this.dsl = dsl;
        this.parser = parser;
        this.auditLogWriter = auditLogWriter;
    }

    @Transactional
    public ImportResponse importCsv(MultipartFile file) {
        Long organizationId = requiredOrg();
        Long userId = CurrentUserContext.getCurrentUserId()
                .orElseThrow(() -> new IllegalStateException("No authenticated user in context."));
        String csv = readCsv(file);

        List<WeighingCsvParser.ParsedRow> rows = parser.parse(csv);
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Import file contains no data rows");
        }

        int imported = 0;
        int skipped = 0;
        List<ImportRowError> errors = new ArrayList<>();
        for (WeighingCsvParser.ParsedRow row : rows) {
            if (row.error() != null) {
                errors.add(new ImportRowError(row.rowNumber(), row.ticketNumber(), row.error()));
            } else if (insert(organizationId, userId, row)) {
                imported++;
            } else {
                skipped++;
            }
        }

        ImportResponse response = new ImportResponse(rows.size(), imported, skipped, List.copyOf(errors));
        writeAudit(organizationId, userId, response);
        return response;
    }

    @Transactional(readOnly = true)
    public PageResponse<WeighingRecordResponse> list(int page, int size) {
        Long organizationId = requiredOrg();
        List<WeighingRecordResponse> content = dsl.select()
                .from(table("weighing_records"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .orderBy(field("weighed_at").desc(), field("id").desc())
                .limit(size).offset(page * size)
                .fetch(this::toResponse);
        Long total = dsl.selectCount()
                .from(table("weighing_records"))
                .where(field("organization_id", Long.class).eq(organizationId))
                .fetchOne(0, long.class);
        return PageResponse.of(content, page, size, total == null ? 0L : total);
    }

    @Transactional(readOnly = true)
    public WeighingRecordResponse get(Long id) {
        Long organizationId = requiredOrg();
        Record row = dsl.select()
                .from(table("weighing_records"))
                .where(field("id", Long.class).eq(id))
                .and(field("organization_id", Long.class).eq(organizationId))
                .fetchOne();
        if (row == null) {
            throw new IllegalArgumentException("Weighing record was not found");
        }
        return toResponse(row);
    }

    private boolean insert(Long organizationId, Long userId, WeighingCsvParser.ParsedRow row) {
        Long id = dsl.insertInto(table("weighing_records"))
                .set(field("organization_id", Long.class), organizationId)
                .set(field("ticket_number", String.class), row.ticketNumber())
                .set(field("device_identifier", String.class), (String) null)
                .set(field("vehicle_number", String.class), row.vehicleNumber())
                .set(field("material", String.class), row.material())
                .set(field("gross_weight", BigDecimal.class), row.grossWeight())
                .set(field("tare_weight", BigDecimal.class), row.tareWeight())
                .set(field("net_weight", BigDecimal.class), row.netWeight())
                .set(field("unit", String.class), row.unit())
                .set(field("weighed_at", OffsetDateTime.class), row.weighedAt())
                .set(field("imported_by", Long.class), userId)
                .onConflictDoNothing()
                .returningResult(field("id", Long.class))
                .fetchOne(field("id", Long.class));
        return id != null;
    }

    private void writeAudit(Long organizationId, Long userId, ImportResponse response) {
        String afterJson = "{\"totalRows\":" + response.totalRows()
                + ",\"imported\":" + response.imported()
                + ",\"skipped\":" + response.skipped()
                + ",\"errors\":" + response.errors().size() + "}";
        auditLogWriter.write(organizationId, userId, "weighing_record", null, "IMPORT", null, afterJson);
    }

    private String readCsv(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Import file is required");
        }
        try (InputStream in = file.getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read import file", e);
        }
    }

    private WeighingRecordResponse toResponse(Record r) {
        return new WeighingRecordResponse(
                r.get("id", Long.class),
                r.get("organization_id", Long.class),
                r.get("ticket_number", String.class),
                r.get("device_identifier", String.class),
                r.get("vehicle_number", String.class),
                r.get("material", String.class),
                r.get("gross_weight", BigDecimal.class),
                r.get("tare_weight", BigDecimal.class),
                r.get("net_weight", BigDecimal.class),
                r.get("unit", String.class),
                r.get("weighed_at", OffsetDateTime.class),
                r.get("imported_by", Long.class),
                r.get("created_at", OffsetDateTime.class));
    }

    private Long requiredOrg() {
        Long id = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        if (id == null) {
            throw new MissingOrganizationContextException();
        }
        return id;
    }
}
