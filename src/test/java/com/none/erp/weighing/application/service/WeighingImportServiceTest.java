package com.none.erp.weighing.application.service;

import com.none.erp.shared.infrastructure.audit.AuditLogWriter;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.support.CurrentUserContextSupport;
import com.none.erp.weighing.application.dto.WeighingDto.ImportResponse;
import org.jooq.DSLContext;
import org.jooq.Field;
import org.jooq.InsertOnDuplicateStep;
import org.jooq.InsertResultStep;
import org.jooq.InsertSetMoreStep;
import org.jooq.InsertSetStep;
import org.jooq.Record;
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
import static org.mockito.ArgumentMatchers.nullable;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * {@link WeighingImportService} talks to jOOQ's DSLContext directly. The insert chain
 * (insertInto/set.../onConflictDoNothing/returningResult/fetchOne) is wired through RETURNS_SELF
 * builder mocks exactly like the servicejob/restaurant service tests; each test stubs only the
 * terminal fetchOne to return the generated id (inserted) or null (duplicate ticket).
 */
@ExtendWith(MockitoExtension.class)
class WeighingImportServiceTest {

    private static final Long USER_ID = 7L;
    private static final Long ORG_ID = 42L;

    private static final String CSV_HEADER =
            "ticket_number,vehicle_number,material,gross_weight,tare_weight,unit,weighed_at\n";
    private static final String ROW_T1 = "T-1,V-1,Cement,1200,400,kg,2026-08-30T10:15:00Z\n";
    private static final String ROW_T2 = "T-2,V-2,Steel,900,100,kg,2026-08-30T11:00:00Z\n";

    private DSLContext dsl;
    private AuditLogWriter auditLogWriter;
    private WeighingImportService service;

    private InsertSetStep<Record> insertBuilder;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        dsl = mock(DSLContext.class);
        auditLogWriter = mock(AuditLogWriter.class);
        service = new WeighingImportService(dsl, new WeighingCsvParser(), auditLogWriter);

        insertBuilder = mock(InsertSetStep.class, withSettings()
                .defaultAnswer(RETURNS_SELF)
                .extraInterfaces(InsertSetMoreStep.class, InsertOnDuplicateStep.class, InsertResultStep.class));
        lenient().doReturn(insertBuilder).when(dsl).insertInto(any(org.jooq.Table.class));
        lenient().doReturn(insertBuilder).when(insertBuilder).set(any(Field.class), nullable(Object.class));
        lenient().doReturn(insertBuilder).when((InsertOnDuplicateStep<Record>) insertBuilder)
                .onConflictDoNothing();
        lenient().doReturn(insertBuilder).when((InsertOnDuplicateStep<Record>) insertBuilder)
                .returningResult(any(Field.class));
    }

    private InsertResultStep<Record> insertResult() {
        return (InsertResultStep<Record>) insertBuilder;
    }

    private MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "scale.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    @AfterEach
    void clear() {
        CurrentUserContextSupport.clear();
    }

    @Test
    void importsValidRowsAndWritesImportAudit() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(insertResult().fetchOne(any(Field.class))).thenReturn(5L, 6L);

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
        when(insertResult().fetchOne(any(Field.class))).thenReturn(5L, (Long) null);

        ImportResponse response = service.importCsv(csvFile(CSV_HEADER + ROW_T1 + ROW_T1));

        assertThat(response.totalRows()).isEqualTo(2);
        assertThat(response.imported()).isEqualTo(1);
        assertThat(response.skipped()).isEqualTo(1);
        assertThat(response.errors()).isEmpty();
    }

    @Test
    void collectsRowErrorsWithoutInsertingInvalidRows() {
        CurrentUserContextSupport.asUser(USER_ID, ORG_ID);
        when(insertResult().fetchOne(any(Field.class))).thenReturn(5L);
        String invalidRow = "T-BAD,V-1,Cement,500,900,kg,2026-08-30T10:15:00Z\n";

        ImportResponse response = service.importCsv(csvFile(CSV_HEADER + ROW_T1 + invalidRow));

        assertThat(response.totalRows()).isEqualTo(2);
        assertThat(response.imported()).isEqualTo(1);
        assertThat(response.errors()).hasSize(1);
        assertThat(response.errors().get(0).rowNumber()).isEqualTo(3);
        assertThat(response.errors().get(0).message()).contains("Tare weight must not exceed gross weight");
        verify(insertResult(), times(1)).fetchOne(any(Field.class));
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
        verify(insertResult(), never()).fetchOne(any(Field.class));
    }

    @Test
    void requiresOrganizationContext() {
        CurrentUserContextSupport.asSuperAdmin(USER_ID);

        assertThatThrownBy(() -> service.importCsv(csvFile(ROW_T1)))
                .isInstanceOf(MissingOrganizationContextException.class);
    }
}
