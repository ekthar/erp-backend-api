package com.none.erp.shared.infrastructure.validator;

import com.none.erp.shared.infrastructure.constant.ApplicationConstants;

public final class PageRequestValidator {

    private PageRequestValidator() {
    }

    public static void validate(int page, int size) {
        validate(page, size, ApplicationConstants.MAX_PAGE_SIZE);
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
