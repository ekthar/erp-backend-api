package com.none.erp.report.service.output;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.none.erp.report.domain.ReportFormat;
import com.none.erp.report.domain.ReportResult;
import com.none.erp.report.domain.ReportRow;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for the three single-responsibility output writers, all consuming
 * the ONE generic {@link ReportResult} model, plus the enum-keyed factory.
 */
class ReportOutputWriterTest {

    private ReportResult sampleResult() {
        Map<String, Object> r1 = new LinkedHashMap<>();
        r1.put("store_id", 5L);
        r1.put("sum_net_amount", 100);
        Map<String, Object> r2 = new LinkedHashMap<>();
        r2.put("store_id", 6L);
        r2.put("sum_net_amount", 250);
        return new ReportResult(List.of("store_id", "sum_net_amount"),
                List.of(new ReportRow(r1), new ReportRow(r2)), 0, 100);
    }

    @Test
    void csvWriterEmitsHeaderThenDelimitedRows() {
        byte[] bytes = new CsvReportWriter().write(sampleResult());
        String csv = new String(bytes);
        String[] lines = csv.split("\r\n");

        assertThat(lines[0]).isEqualTo("store_id,sum_net_amount");
        assertThat(lines[1]).isEqualTo("5,100");
        assertThat(lines[2]).isEqualTo("6,250");
    }

    @Test
    void csvWriterQuotesValuesContainingDelimiters() {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("label", "a,b\"c");
        ReportResult result = new ReportResult(List.of("label"),
                List.of(new ReportRow(row)), 0, 100);

        String csv = new String(new CsvReportWriter().write(result));

        assertThat(csv).contains("\"a,b\"\"c\"");
    }

    @Test
    void jsonWriterEmitsColumnsAndRowObjects() {
        byte[] bytes = new JsonReportWriter(new ObjectMapper()).write(sampleResult());
        String json = new String(bytes);

        assertThat(json).contains("\"columns\":[\"store_id\",\"sum_net_amount\"]");
        assertThat(json).contains("\"rowCount\":2");
        assertThat(json).contains("\"store_id\":5");
        assertThat(json).contains("\"sum_net_amount\":250");
    }

    @Test
    void excelWriterProducesReadableWorkbookWithHeaderAndRows() throws Exception {
        byte[] bytes = new ExcelReportWriter().write(sampleResult());

        try (Workbook workbook = new XSSFWorkbook(new ByteArrayInputStream(bytes))) {
            Sheet sheet = workbook.getSheet(ExcelReportWriter.SHEET_NAME);
            assertThat(sheet).isNotNull();

            Row header = sheet.getRow(0);
            assertThat(header.getCell(0).getStringCellValue()).isEqualTo("store_id");
            assertThat(header.getCell(1).getStringCellValue()).isEqualTo("sum_net_amount");

            Row first = sheet.getRow(1);
            assertThat(first.getCell(0).getNumericCellValue()).isEqualTo(5d);
            assertThat(first.getCell(1).getNumericCellValue()).isEqualTo(100d);

            Row second = sheet.getRow(2);
            assertThat(second.getCell(1).getNumericCellValue()).isEqualTo(250d);
        }
    }

    @Test
    void factorySelectsWriterByFormat() {
        ReportOutputWriterFactory factory = new ReportOutputWriterFactory(List.of(
                new JsonReportWriter(new ObjectMapper()),
                new CsvReportWriter(),
                new ExcelReportWriter()));

        assertThat(factory.writerFor(ReportFormat.CSV)).isInstanceOf(CsvReportWriter.class);
        assertThat(factory.writerFor(ReportFormat.JSON)).isInstanceOf(JsonReportWriter.class);
        assertThat(factory.writerFor(ReportFormat.EXCEL)).isInstanceOf(ExcelReportWriter.class);
    }
}
