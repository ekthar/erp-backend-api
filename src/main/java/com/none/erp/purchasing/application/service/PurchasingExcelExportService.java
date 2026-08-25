package com.none.erp.purchasing.application.service;

import com.none.erp.purchasing.domain.repository.PurchasingExportRepository;
import com.none.erp.purchasing.domain.repository.PurchasingExportRepository.GoodsReceiptExportRow;
import com.none.erp.purchasing.domain.repository.PurchasingExportRepository.PurchaseInvoiceExportRow;
import com.none.erp.purchasing.domain.repository.PurchasingExportRepository.PurchaseOrderExportRow;
import com.none.erp.purchasing.domain.repository.PurchasingExportRepository.PurchaseReturnExportRow;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.List;

@Service
public class PurchasingExcelExportService {
    private static final List<String> ORDER_HEADERS = List.of(
            "Order ID", "Store ID", "Supplier ID", "Warehouse ID", "Order No", "Order Date",
            "Expected Date", "Status", "Version", "Line ID", "Product ID", "Product Unit ID",
            "Ordered Quantity", "Received Quantity", "Unit Cost");
    private static final List<String> RECEIPT_HEADERS = List.of(
            "Receipt ID", "Store ID", "Warehouse ID", "Supplier ID", "Purchase Order ID", "Receipt No",
            "Received At", "Status", "Line ID", "Product ID", "Batch ID", "Product Unit ID", "Received Quantity",
            "Unit Cost", "Expiry Date", "Landed Cost");
    private static final List<String> INVOICE_HEADERS = List.of(
            "Invoice ID", "Store ID", "Supplier ID", "Invoice No", "Invoice Date", "Due Date", "Subtotal",
            "Tax Amount", "Grand Total", "Status", "Line ID", "Product ID", "Batch ID", "Quantity", "Unit Cost",
            "Discount Amount", "Line Tax Amount", "Net Amount");
    private static final List<String> RETURN_HEADERS = List.of(
            "Return ID", "Store ID", "Supplier ID", "Purchase Invoice ID", "Goods Receipt ID", "Return No",
            "Status", "Subtotal", "Tax Amount", "Grand Total", "Created At", "Line ID", "Receipt Line ID",
            "Product ID", "Batch ID", "Quantity", "Unit Cost", "Amount");

    private final PurchasingExportRepository repository;

    public PurchasingExcelExportService(PurchasingExportRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public byte[] export(Long storeId, Long supplierId, String status) {
        Long organizationId = organizationId();
        return workbook(List.of(new SheetData("Purchase Orders", ORDER_HEADERS,
                repository.findPurchaseOrders(organizationId, storeId, supplierId, status).stream()
                        .map(this::orderValues).toList())));
    }

    @Transactional(readOnly = true)
    public byte[] exportAll(Long storeId, Long supplierId, String status) {
        Long organizationId = organizationId();
        return workbook(List.of(
                new SheetData("Purchase Orders", ORDER_HEADERS, repository.findPurchaseOrders(organizationId, storeId, supplierId, status).stream().map(this::orderValues).toList()),
                new SheetData("Goods Receipts", RECEIPT_HEADERS, repository.findGoodsReceipts(organizationId, storeId, supplierId, status).stream().map(this::receiptValues).toList()),
                new SheetData("Purchase Invoices", INVOICE_HEADERS, repository.findPurchaseInvoices(organizationId, storeId, supplierId, status).stream().map(this::invoiceValues).toList()),
                new SheetData("Purchase Returns", RETURN_HEADERS, repository.findPurchaseReturns(organizationId, storeId, supplierId, status).stream().map(this::returnValues).toList())));
    }

    private byte[] workbook(List<SheetData> sheets) {
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(200);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            workbook.setCompressTempFiles(true);
            for (SheetData data : sheets) {
                Sheet sheet = workbook.createSheet(data.name());
                Row header = sheet.createRow(0);
                for (int i = 0; i < data.headers().size(); i++) write(header.createCell(i), data.headers().get(i));
                for (int rowIndex = 0; rowIndex < data.rows().size(); rowIndex++) {
                    Row row = sheet.createRow(rowIndex + 1);
                    Object[] values = data.rows().get(rowIndex);
                    for (int column = 0; column < values.length; column++) write(row.createCell(column), values[column]);
                }
                sheet.createFreezePane(0, 1);
                sheet.setAutoFilter(new CellRangeAddress(0, Math.max(data.rows().size(), 1), 0, data.headers().size() - 1));
            }
            workbook.write(output);
            workbook.dispose();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to generate purchasing export", exception);
        }
    }

    private Long organizationId() {
        return CurrentUserContext.getCurrentOrganizationId().orElseThrow(MissingOrganizationContextException::new);
    }

    private Object[] orderValues(PurchaseOrderExportRow r) {
        return new Object[]{r.orderId(), r.storeId(), r.supplierId(), r.warehouseId(), r.orderNo(), r.orderDate(), r.expectedDate(), r.status(), r.version(), r.lineId(), r.productId(), r.productUnitId(), r.orderedQty(), r.receivedQty(), r.unitCost()};
    }

    private Object[] receiptValues(GoodsReceiptExportRow r) {
        return new Object[]{r.receiptId(), r.storeId(), r.warehouseId(), r.supplierId(), r.purchaseOrderId(), r.receiptNo(), r.receivedAt(), r.status(), r.lineId(), r.productId(), r.batchId(), r.productUnitId(), r.receivedQty(), r.unitCost(), r.expiryDate(), r.landedCost()};
    }

    private Object[] invoiceValues(PurchaseInvoiceExportRow r) {
        return new Object[]{r.invoiceId(), r.storeId(), r.supplierId(), r.invoiceNo(), r.invoiceDate(), r.dueDate(), r.subtotal(), r.taxAmount(), r.grandTotal(), r.status(), r.lineId(), r.productId(), r.batchId(), r.quantity(), r.unitCost(), r.discountAmount(), r.lineTaxAmount(), r.netAmount()};
    }

    private Object[] returnValues(PurchaseReturnExportRow r) {
        return new Object[]{r.returnId(), r.storeId(), r.supplierId(), r.invoiceId(), r.receiptId(), r.returnNo(), r.status(), r.subtotal(), r.taxAmount(), r.grandTotal(), r.createdAt(), r.lineId(), r.receiptLineId(), r.productId(), r.batchId(), r.quantity(), r.unitCost(), r.amount()};
    }

    private void write(Cell cell, Object value) {
        cell.setCellType(CellType.STRING);
        cell.setCellValue(value == null ? "" : String.valueOf(value));
    }

    private record SheetData(String name, List<String> headers, List<Object[]> rows) {
    }
}
