package com.none.erp.product.application.service;

import com.none.erp.barcode.domain.model.Barcode;
import com.none.erp.barcode.domain.repository.BarcodeRepository;
import com.none.erp.product.domain.model.Product;
import com.none.erp.product.domain.repository.ProductRepository;
import com.none.erp.shared.infrastructure.exception.MissingOrganizationContextException;
import com.none.erp.shared.infrastructure.security.CurrentUserContext;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class ProductExcelExportService {
    private static final List<String> HEADERS = List.of(
            "ID", "Organization ID", "SKU", "Name", "Description", "Category ID", "Brand ID", "Product Type",
            "Track Batch", "Track Serial", "Track Expiry", "Active", "Auto Barcode", "Manual Barcode",
            "Created At", "Updated At");

    private final ProductRepository productRepository;
    private final BarcodeRepository barcodeRepository;

    public ProductExcelExportService(ProductRepository productRepository, BarcodeRepository barcodeRepository) {
        this.productRepository = productRepository;
        this.barcodeRepository = barcodeRepository;
    }

    @Transactional(readOnly = true)
    public byte[] export(String search, Boolean active) {
        Long organizationId = CurrentUserContext.getCurrentOrganizationId()
                .orElseThrow(MissingOrganizationContextException::new);
        List<Product> products = productRepository.findAllForExport(organizationId, search, active);
        Map<Long, String> autoBarcodes = new HashMap<>();
        Map<Long, String> manualBarcodes = new HashMap<>();
        barcodeRepository.findAllByOrganizationId(organizationId).forEach(barcode -> {
            if ("AUTO".equalsIgnoreCase(barcode.getKind())) autoBarcodes.put(barcode.getProductId(), barcode.getBarcode());
            if ("MANUAL".equalsIgnoreCase(barcode.getKind())) manualBarcodes.put(barcode.getProductId(), barcode.getBarcode());
        });
        try (SXSSFWorkbook workbook = new SXSSFWorkbook(200);
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            workbook.setCompressTempFiles(true);
            Sheet sheet = workbook.createSheet("Products");
            Row header = sheet.createRow(0);
            for (int i = 0; i < HEADERS.size(); i++) {
                text(header.createCell(i), HEADERS.get(i));
            }
            for (int index = 0; index < products.size(); index++) {
                Product product = products.get(index);
                String auto = autoBarcodes.get(product.getId());
                String manual = manualBarcodes.get(product.getId());
                Row row = sheet.createRow(index + 1);
                text(row.createCell(0), product.getId());
                text(row.createCell(1), product.getOrganizationId());
                text(row.createCell(2), product.getSku());
                text(row.createCell(3), product.getName());
                text(row.createCell(4), product.getDescription());
                text(row.createCell(5), product.getCategoryId());
                text(row.createCell(6), product.getBrandId());
                text(row.createCell(7), product.getProductType());
                text(row.createCell(8), product.isTrackBatch());
                text(row.createCell(9), product.isTrackSerial());
                text(row.createCell(10), product.isTrackExpiry());
                text(row.createCell(11), product.isActive());
                text(row.createCell(12), auto);
                text(row.createCell(13), manual);
                text(row.createCell(14), product.getCreatedAt());
                text(row.createCell(15), product.getUpdatedAt());
            }
            sheet.createFreezePane(0, 1);
            sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(0, Math.max(products.size(), 1), 0, HEADERS.size() - 1));
            workbook.write(output);
            workbook.dispose();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to generate product export", exception);
        }
    }

    private void text(Cell cell, Object value) {
        cell.setCellType(CellType.STRING);
        cell.setCellValue(value == null ? "" : String.valueOf(value));
    }
}
