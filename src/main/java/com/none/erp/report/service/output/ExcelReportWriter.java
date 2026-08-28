package com.none.erp.report.service.output;

import com.none.erp.report.domain.ReportFormat;
import com.none.erp.report.domain.ReportResult;
import com.none.erp.report.domain.ReportRow;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Component;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.temporal.Temporal;

/**
 * Renders a {@link ReportResult} into an XLSX workbook (Apache POI). A single
 * sheet named {@code Report} holds a bold header row of column names followed by
 * one row per result row. Numeric cells are written as numbers so the workbook is
 * analysable in a spreadsheet; everything else is written as text.
 */
@Component
public class ExcelReportWriter implements ReportOutputWriter {

    static final String SHEET_NAME = "Report";

    @Override
    public ReportFormat format() {
        return ReportFormat.EXCEL;
    }

    @Override
    public byte[] write(ReportResult result) {
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            Sheet sheet = workbook.createSheet(SHEET_NAME);
            CellStyle headerStyle = headerStyle(workbook);

            Row header = sheet.createRow(0);
            int columnIndex = 0;
            for (String column : result.columns()) {
                Cell cell = header.createCell(columnIndex++);
                cell.setCellValue(column);
                cell.setCellStyle(headerStyle);
            }

            int rowIndex = 1;
            for (ReportRow row : result.rows()) {
                Row sheetRow = sheet.createRow(rowIndex++);
                int cellIndex = 0;
                for (String column : result.columns()) {
                    writeCell(sheetRow.createCell(cellIndex++), row.get(column));
                }
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Failed to render report result to an Excel workbook", exception);
        }
    }

    private CellStyle headerStyle(Workbook workbook) {
        CellStyle style = workbook.createCellStyle();
        Font font = workbook.createFont();
        font.setBold(true);
        style.setFont(font);
        return style;
    }

    private void writeCell(Cell cell, Object value) {
        if (value == null) {
            cell.setBlank();
        } else if (value instanceof Number number) {
            cell.setCellValue(number.doubleValue());
        } else if (value instanceof BigDecimal decimal) {
            cell.setCellValue(decimal.doubleValue());
        } else if (value instanceof Boolean bool) {
            cell.setCellValue(bool);
        } else if (value instanceof Temporal) {
            cell.setCellValue(value.toString());
        } else {
            cell.setCellValue(String.valueOf(value));
        }
    }
}
