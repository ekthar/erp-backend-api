package com.none.erp.purchasing.application.service;

import com.none.erp.purchasing.domain.repository.PurchasingExportRepository;
import com.none.erp.purchasing.domain.repository.PurchasingExportRepository.PurchaseOrderExportRow;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

@Service
public class PurchasingExcelExportService {
    private static final List<String> HEADERS = List.of(
            "Order ID", "Store ID", "Supplier ID", "Warehouse ID", "Order No", "Order Date",
            "Expected Date", "Status", "Version", "Line ID", "Product ID", "Product Unit ID",
            "Ordered Quantity", "Received Quantity", "Unit Cost");

    private final PurchasingExportRepository repository;

    public PurchasingExcelExportService(PurchasingExportRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public byte[] export(Long storeId, Long supplierId, String status) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
        List<PurchaseOrderExportRow> rows = repository.findPurchaseOrders(organizationId, storeId, supplierId, status);
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(200);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            workbook.setCompressTempFiles(true);
            Sheet sheet = workbook.createSheet("Purchase Orders");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.size(); i++) write(header.createCell(i), HEADERS.get(i));
            for (int i = 0; i < rows.size(); i++) {
                PurchaseOrderExportRow rowData = rows.get(i);
                Row row = sheet.createRow(i + 1);
                write(row.createCell(0), rowData.orderId());
                write(row.createCell(1), rowData.storeId());
                write(row.createCell(2), rowData.supplierId());
                write(row.createCell(3), rowData.warehouseId());
                write(row.createCell(4), rowData.orderNo());
                write(row.createCell(5), rowData.orderDate());
                write(row.createCell(6), rowData.expectedDate());
                write(row.createCell(7), rowData.status());
                write(row.createCell(8), rowData.version());
                write(row.createCell(9), rowData.lineId());
                write(row.createCell(10), rowData.productId());
                write(row.createCell(11), rowData.productUnitId());
                write(row.createCell(12), rowData.orderedQty());
                write(row.createCell(13), rowData.receivedQty());
                write(row.createCell(14), rowData.unitCost());
            }
            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(rows.size(), 1), 0, HEADERS.size() - 1));
            workbook.write(output);
            workbook.dispose();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to generate purchasing export", exception);
        }
    }

    private void write(Cell cell, Object value) {
        cell.setCellType(CellType.STRING);
        cell.setCellValue(value == null ? "" : String.valueOf(value));
    }
}
