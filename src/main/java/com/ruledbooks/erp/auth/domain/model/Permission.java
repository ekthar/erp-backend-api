package com.ruledbooks.erp.auth.domain.model;

import java.time.OffsetDateTime;

public class Permission {

    private Long id;
    private String code;
    private String module;
    private String description;
    private OffsetDateTime createdAt;

    public Permission() {
    }

    public Permission(Long id, String code, String module, String description, OffsetDateTime createdAt) {
        this.id = id;
        this.code = code;
        this.module = module;
        this.description = description;
        this.createdAt = createdAt;
    }

    // Static Factory Method for Creating New Permissions
    public static Permission create(String code, String module, String description) {
        Permission permission = new Permission();
        permission.setCode(code);
        permission.setModule(module);
        permission.setDescription(description);
        return permission;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getCode() {
        return code;
    }

    public void setCode(String code) {
        this.code = code;
    }

    public String getModule() {
        return module;
    }

    public void setModule(String module) {
        this.module = module;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public OffsetDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(OffsetDateTime createdAt) {
        this.createdAt = createdAt;
    }
}