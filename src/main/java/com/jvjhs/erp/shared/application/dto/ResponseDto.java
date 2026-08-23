package com.jvjhs.erp.shared.application.dto;

public class ResponseDto {
    public record PageResult<T>(
            java.util.List<T> content,
            long totalElements
    ) {}
}
