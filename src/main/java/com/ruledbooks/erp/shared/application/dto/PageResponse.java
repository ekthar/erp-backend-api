package com.ruledbooks.erp.shared.application.dto;

import java.util.List;

public record PageResponse<T>(
        List<T> content,
        int page,
        int size,
        long totalElements,
        int totalPages,
        boolean isFirst,
        boolean isLast
) {
    public static <T> PageResponse<T> of(List<T> content, int page, int size, long totalElements) {
        int totalPages = (int) Math.ceil((double) totalElements / size);
        boolean isFirst = page == 0;
        boolean isLast = (page + 1) * size >= totalElements;

        return new PageResponse<>(
                content,
                page,
                size,
                totalElements,
                totalPages,
                isFirst,
                isLast
        );
    }
}