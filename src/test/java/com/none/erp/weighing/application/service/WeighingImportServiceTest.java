package com.none.erp.weighing.application.service;

import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.weighing.application.dto.WeighingDto.ImportResponse;
import com.none.erp.weighing.domain.repository.WeighingRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit coverage for {@link WeighingImportService} against the {@link WeighingRepository} port:
 * audit-write verification, duplicate-ticket dedupe skip, per-row error handling, and the
 * organization-context requirement.
 */
@ExtendWith(MockitoExtension.class)
class WeighingImportServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    private static final String CSV_HEADER =
            "ticket_number,vehicle_number,material,gross_weight,tare_weight,unit,weighed_at\n";
    private static final String ROW_T1 = "T-1,V-1,Cement,1200,400,kg,2026-08-30T10:15:00Z\n";
    private static final String ROW_T2 = "T-2,V-2,Steel,900,100,kg,2026-08-30T11:00:00Z\n";

    @Mock
    private WeighingRepository weighingRepository;

    @Mock
    private AuditLogWriter auditLogWriter;

    private WeighingImportService service;

    @BeforeEach
    void setUp() {
        service = new WeighingImportService(weighingRepository, new WeighingCsvParser(), auditLogWriter);
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    private MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "scale.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void importsValidRowsAndWritesImportAudit() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(weighingRepository.insertImportRow(eq(ORG_ID), eq(USER_ID), any(), any())).thenReturn(true, true);

        ImportResponse response = service.importCsv(csvFile(CSV_HEADER + ROW_T1 + ROW_T2));

        assertThat(response.totalRows()).isEqualTo(2);
        assertThat(response.imported()).isEqualTo(2);
        assertThat(response.skipped()).isZero();
        assertThat(response.errors()).isEmpty();
        verify(auditLogWriter).write(eq(ORG_ID), eq(USER_ID), eq("weighing_record"), isNull(),
                eq("IMPORT"), isNull(), contains("\"imported\":2"));
    }

    @Test
    void countsDuplicateTicketNumbersAsSkipped() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(weighingRepository.insertImportRow(eq(ORG_ID), eq(USER_ID), any(), any())).thenReturn(true, false);

        ImportResponse response = service.importCsv(csvFile(CSV_HEADER + ROW_T1 + ROW_T1));

        assertThat(response.totalRows()).isEqualTo(2);
        assertThat(response.imported()).isEqualTo(1);
        assertThat(response.skipped()).isEqualTo(1);
        assertThat(response.errors()).isEmpty();
    }

    @Test
    void collectsRowErrorsWithoutInsertingInvalidRows() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(weighingRepository.insertImportRow(eq(ORG_ID), eq(USER_ID), any(), any())).thenReturn(true);
        String invalidRow = "T-BAD,V-1,Cement,500,900,kg,2026-08-30T10:15:00Z\n";

        ImportResponse response = service.importCsv(csvFile(CSV_HEADER + ROW_T1 + invalidRow));

        assertThat(response.totalRows()).isEqualTo(2);
        assertThat(response.imported()).isEqualTo(1);
        assertThat(response.errors()).hasSize(1);
        assertThat(response.errors().get(0).rowNumber()).isEqualTo(3);
        assertThat(response.errors().get(0).message()).contains("Tare weight must not exceed gross weight");
        verify(weighingRepository, times(1)).insertImportRow(any(), any(), any(), any());
        verify(auditLogWriter).write(eq(ORG_ID), eq(USER_ID), eq("weighing_record"), isNull(),
                eq("IMPORT"), isNull(), contains("\"errors\":1"));
    }

    @Test
    void rejectsEmptyFile() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);

        assertThatThrownBy(() -> service.importCsv(csvFile("")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Import file is required");
    }

    @Test
    void rejectsFileWithoutDataRows() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);

        assertThatThrownBy(() -> service.importCsv(csvFile(CSV_HEADER + "\n\n")))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("contains no data rows");
        verify(weighingRepository, never()).insertImportRow(any(), any(), any(), any());
    }

    @Test
    void requiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.importCsv(csvFile(ROW_T1)))
                .isInstanceOf(MissingOrganizationContextException.class);
    }
}
