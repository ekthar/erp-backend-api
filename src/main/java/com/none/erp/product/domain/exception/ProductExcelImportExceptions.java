package com.none.erp.product.domain.exception;

public final class ProductExcelImportExceptions {
    private ProductExcelImportExceptions() {
    }

    public static class InvalidWorkbook extends IllegalArgumentException {
        public InvalidWorkbook(String message) {
            super(message);
        }
    }

    public static class ImportNotFound extends IllegalArgumentException {
        public ImportNotFound(Long id) {
            super("Product import batch not found: " + id);
        }
    }

    public static class ImportNotCommitable extends IllegalStateException {
        public ImportNotCommitable(Long id, String status) {
            super("Product import batch " + id + " cannot be committed from status " + status);
        }
    }

    public static class ImportTokenMismatch extends IllegalStateException {
        public ImportTokenMismatch() {
            super("Import commit token is missing or invalid; use the token returned when the workbook was uploaded");
        }
    }
}
