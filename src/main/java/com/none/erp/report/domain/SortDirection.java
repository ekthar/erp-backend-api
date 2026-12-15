package com.none.erp.report.domain;

public enum SortDirection {
    ASC,
    DESC;

    public String code() {
        return name();
    }

    public static SortDirection fromCode(String code) {
        if (code == null) {
            throw new IllegalArgumentException("Sort direction code must not be null");
        }
        for (SortDirection value : values()) {
            if (value.code().equalsIgnoreCase(code)) {
                return value;
            }
        }
        throw new IllegalArgumentException("Unknown sort direction: " + code);
    }
}
