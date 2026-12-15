package com.none.erp.weighing.application.service;

import com.none.erp.shared.application.dto.PageResponse;
import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import com.none.erp.weighing.application.dto.WeighingDto.ImportResponse;
import com.none.erp.weighing.application.dto.WeighingDto.ImportRowError;
import com.none.erp.weighing.application.dto.WeighingDto.WeighingRecordResponse;
import com.none.erp.weighing.domain.repository.WeighingRepository;
import com.none.erp.weighing.domain.repository.WeighingRepository.ImportRow;
import com.none.erp.weighing.domain.repository.WeighingRepository.WeighingRow;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class WeighingImportService {

    private final WeighingRepository weighingRepository;
    private final WeighingCsvParser parser;
    private final AuditLogWriter auditLogWriter;

    public WeighingImportService(WeighingRepository weighingRepository, WeighingCsvParser parser,
                                 AuditLogWriter auditLogWriter) {
        this.weighingRepository = weighingRepository;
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
            } else if (weighingRepository.insertImportRow(organizationId, userId, OffsetDateTime.now(),
                    toImportRow(row))) {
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
        List<WeighingRecordResponse> content = weighingRepository
                .findByOrganizationId(organizationId, size, page * size)
                .stream()
                .map(this::toResponse)
                .toList();
        long total = weighingRepository.countByOrganizationId(organizationId);
        return PageResponse.of(content, page, size, total);
    }

    @Transactional(readOnly = true)
    public WeighingRecordResponse get(Long id) {
        Long organizationId = requiredOrg();
        WeighingRow row = weighingRepository.findByIdAndOrganizationId(id, organizationId)
                .orElseThrow(() -> new IllegalArgumentException("Weighing record was not found"));
        return toResponse(row);
    }

    private ImportRow toImportRow(WeighingCsvParser.ParsedRow row) {
        return new ImportRow(
                row.ticketNumber(),
                row.vehicleNumber(),
                row.material(),
                row.grossWeight(),
                row.tareWeight(),
                row.netWeight(),
                row.unit(),
                row.weighedAt());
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

    private WeighingRecordResponse toResponse(WeighingRow row) {
        return new WeighingRecordResponse(
                row.id(),
                row.organizationId(),
                row.ticketNumber(),
                row.deviceIdentifier(),
                row.vehicleNumber(),
                row.material(),
                row.grossWeight(),
                row.tareWeight(),
                row.netWeight(),
                row.unit(),
                row.weighedAt(),
                row.importedBy(),
                row.createdAt());
    }

    private Long requiredOrg() {
        Long id = CurrentUserContext.getCurrentOrganizationId().orElse(null);
        if (id == null) {
            throw new MissingOrganizationContextException();
        }
        return id;
    }
}
