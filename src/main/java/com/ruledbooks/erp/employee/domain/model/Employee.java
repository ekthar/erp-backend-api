package com.ruledbooks.erp.employee.domain.model;

import java.time.OffsetDateTime;

public class Employee {

    private final Long id;
    private final Long organizationId;
    private final String employeeCode;
    private final String name;
    private final String phone;
    private final String designation;
    private final Boolean isActive;
    private final OffsetDateTime createdAt;
    private final OffsetDateTime updatedAt;

    public Employee(Long id, Long organizationId, String employeeCode, String name,
                    String phone, String designation, Boolean isActive,
                    OffsetDateTime createdAt, OffsetDateTime updatedAt) {
        this.id = id;
        this.organizationId = organizationId;
        this.employeeCode = employeeCode;
        this.name = name;
        this.phone = phone;
        this.designation = designation;
        this.isActive = isActive;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getId() { return id; }
    public Long getOrganizationId() { return organizationId; }
    public String getEmployeeCode() { return employeeCode; }
    public String getName() { return name; }
    public String getPhone() { return phone; }
    public String getDesignation() { return designation; }
    public Boolean isActive() { return isActive; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
    public OffsetDateTime getUpdatedAt() { return updatedAt; }
}