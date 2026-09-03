package com.none.erp.shared.infrastructure.validator;

import com.none.erp.shared.infrastructure.constant.ApplicationConstants;

import java.util.function.IntSupplier;

public final class PageRequestValidator {

    private PageRequestValidator() {
    }

    /**
     * Database override for the maximum page size (item 54). A Spring-managed configurer swaps
     * this supplier at startup; until then (and in unit tests) the config-file default applies.
     */
    private static volatile IntSupplier maxPageSizeSupplier = () -> ApplicationConstants.MAX_PAGE_SIZE;

    public static void configureMaxPageSize(IntSupplier supplier) {
        maxPageSizeSupplier = supplier == null ? () -> ApplicationConstants.MAX_PAGE_SIZE : supplier;
    }

    public static void validate(int page, int size) {
        validate(page, size, maxPageSizeSupplier.getAsInt());
    }

    public static void validate(int page, int size, int maxSize) {
        if (page < 0) {
            throw new IllegalArgumentException("Page must be greater than or equal to zero");
        }
        if (size <= 0 || size > maxSize) {
            throw new IllegalArgumentException("Page size must be between 1 and " + maxSize);
        }
    }
}
